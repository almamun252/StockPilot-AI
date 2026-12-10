package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import bd.edu.diu.stockpilot.config.DatabaseConfiguration;
import bd.edu.diu.stockpilot.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class IntakePersistenceTest {
    @Test void upgradesV003WithoutChangingExistingCatalogAccountsRatesOrChecksums() throws Exception {
        Path root=Path.of("target/test-databases"); Files.createDirectories(root);
        Path file=Files.createTempDirectory(root,"v004-upgrade-").resolve("db.sqlite3").toAbsolutePath();
        StandardEnvironment environment=new StandardEnvironment();
        TestPropertyValues.of("stockpilot.database.path="+file,"stockpilot.database.allow-create=true").applyTo(environment);
        var source=new DatabaseConfiguration().dataSource(environment); new SchemaMigrationRunner(source,true,3).migrate();
        JdbcTemplate jdbc=new JdbcTemplate(source); String user=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO users(id,email,display_name,password_hash,role,status,created_at) VALUES (?,?,?,?,?,?,?)",
                user,"upgrade@example.invalid","Synthetic","synthetic-only-database-fixture","SYSTEM_ADMIN","ACTIVE","2026-12-01T00:00:00Z");
        String category=UUID.randomUUID().toString(); jdbc.update("INSERT INTO product_categories(id,name) VALUES (?,?)",category,"Synthetic");
        String warehouse=UUID.randomUUID().toString(),unit=UUID.randomUUID().toString(),product=UUID.randomUUID().toString(),rate=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO warehouses(id,operator_id,name,location) VALUES (?,?,?,?)",warehouse,user,"Synthetic facility","Synthetic");
        jdbc.update("INSERT INTO storage_units(id,warehouse_id,code,storage_type,capacity_grams) VALUES (?,?,?,?,?)",unit,warehouse,"UPGRADE-UNIT","GENERAL",1000000);
        jdbc.update("INSERT INTO products(id,category_id,name,shelf_life_days,min_temperature_centi_c,max_temperature_centi_c,requires_airflow) VALUES (?,?,?,?,?,?,?)",product,category,"Synthetic product",20,0,3000,0);
        jdbc.update("INSERT INTO product_storage_types VALUES (?,?)",product,"GENERAL");
        jdbc.update("INSERT INTO storage_rates(id,storage_unit_id,effective_from,period,base_micros_per_kg,energy_micros_per_kg,ventilation_micros_per_kg) VALUES (?,?,?,?,?,?,?)",rate,unit,"2026-12-01T00:00:00Z","DAILY",123456,0,0);
        jdbc.update("INSERT INTO audit_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),user,"SYNTHETIC_CONFIG","WAREHOUSE",warehouse,"2026-12-01T00:00:00Z",UUID.randomUUID().toString(),"Synthetic upgrade fixture");
        Map<String,List<Map<String,Object>>> previous=new HashMap<>();
        for (String table:List.of("warehouses","storage_units","products","product_storage_types","storage_rates","audit_events")) {
            previous.put(table,jdbc.queryForList("SELECT * FROM "+table));
        }
        List<Map<String,Object>> users=jdbc.queryForList("SELECT * FROM users");
        List<Map<String,Object>> categories=jdbc.queryForList("SELECT * FROM product_categories");
        List<Map<String,Object>> checksums=jdbc.queryForList("SELECT * FROM schema_migrations");
        new SchemaMigrationRunner(source,true,4).migrate(); new SchemaMigrationRunner(source,false,4).migrate();
        for (String table:previous.keySet()) { assertEquals(previous.get(table),jdbc.queryForList("SELECT * FROM "+table)); }
        assertEquals(users,jdbc.queryForList("SELECT * FROM users")); assertEquals(categories,jdbc.queryForList("SELECT * FROM product_categories"));
        assertEquals(checksums,jdbc.queryForList("SELECT * FROM schema_migrations WHERE version<=3"));
        assertEquals(18,jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name NOT LIKE 'sqlite_%'",Integer.class));
        assertThrows(IllegalStateException.class,()->new SchemaMigrationRunner(source,false,3).migrate());
    }
    @Test void twoConcurrentDepositsCannotOverfillTheSameUnit() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            String one=f.approved("700"); String two=f.approved("700");
            List<Boolean> results=compete(()->f.deposit(one,"700"),()->f.deposit(two,"700"));
            assertEquals(1,results.stream().filter(Boolean::booleanValue).count());
            assertEquals(700000L,f.jdbc.queryForObject("SELECT SUM(remaining_grams) FROM storage_batches",Long.class));
            assertEquals(1,f.jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements",Integer.class));
            assertEquals(new BigDecimal("300.000"),f.server.context.getBean(CatalogRepository.class).unit(f.unitId).getDomain().getCapacityKg()
                    .subtract(f.server.context.getBean(CatalogRepository.class).unit(f.unitId).getOccupiedKg()));
        }
    }
    @Test void concurrentDuplicateRequestProducesOneBatchAndMovement() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            String request=f.approved("10");
            List<Boolean> results=compete(()->f.deposit(request,"10"),()->f.deposit(request,"10"));
            assertEquals(1,results.stream().filter(Boolean::booleanValue).count());
            for (String table:List.of("stock_deposits","storage_batches","stock_movements")) {
                assertEquals(1,f.jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));
            }
        }
    }
    private List<Boolean> compete(Callable<?> first,Callable<?> second) throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        try {
            List<Future<Boolean>> results=new ArrayList<>();
            for (Callable<?> action:List.of(first,second)) {
                results.add(pool.submit(()->{
                    start.await();
                    try { action.call(); return true; }
                    catch (AccountException expected) { assertEquals(AccountException.Kind.CONFLICT,expected.getKind()); return false; }
                }));
            }
            start.countDown();
            return List.of(results.get(0).get(15,TimeUnit.SECONDS),results.get(1).get(15,TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
    @Test void auditFailureRollsBackTheEntirePhysicalDeposit() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            String request=f.approved("50"); long events=f.jdbc.queryForObject("SELECT COUNT(*) FROM storage_request_events",Long.class);
            f.jdbc.execute("CREATE TRIGGER synthetic_deposit_failure BEFORE INSERT ON audit_events WHEN NEW.operation='P06_DEPOSIT' BEGIN SELECT RAISE(ABORT,'Synthetic audit failure'); END;");
            assertThrows(org.springframework.dao.DataAccessException.class,()->f.deposit(request,"50"));
            for (String table:List.of("stock_deposits","storage_batches","stock_movements")) { assertEquals(0,f.jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)); }
            assertEquals(events,f.jdbc.queryForObject("SELECT COUNT(*) FROM storage_request_events",Long.class));
            assertEquals(0,f.jdbc.queryForObject("SELECT COUNT(*) FROM idempotency_requests WHERE operation='P06_DEPOSIT'",Integer.class));
            assertEquals(RequestStatus.APPROVED,f.intake.request(f.ownerId,request).getStatus());
            assertEquals(new BigDecimal("0.000"),f.server.context.getBean(CatalogRepository.class).unit(f.unitId).getOccupiedKg());
            f.jdbc.execute("DROP TRIGGER synthetic_deposit_failure"); assertNotNull(f.deposit(request,"50"));
        }
    }
    @Test void databaseSafeguardsRetainMovementReceiptAndBatchEvidence() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            var batch=f.deposit(f.approved("50"),"50");
            for (String table:List.of("stock_movements","stock_deposits","intake_inspections","storage_request_events","storage_batches","storage_requests")) {
                assertThrows(org.springframework.dao.DataAccessException.class,()->f.jdbc.update("DELETE FROM "+table));
            }
            assertThrows(org.springframework.dao.DataAccessException.class,()->f.jdbc.update("UPDATE storage_batches SET remaining_grams=0 WHERE id=?",batch.getId()));
            assertThrows(org.springframework.dao.DataAccessException.class,()->f.jdbc.update("UPDATE storage_units SET capacity_grams=1 WHERE id=?",f.unitId));
            assertThrows(AccountException.class,()->f.catalog.assignUnit(f.server.adminId,f.unitId,null,f.key()));
        }
    }
    @Test void rateChangesAffectNewDepositsOnly() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            var old=f.deposit(f.approved("10"),"10");
            Instant next=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusSeconds(2);
            var rate=f.catalog.addRate(f.managerId,f.unitId,next,BillingPeriod.MONTHLY_30_DAY,new BigDecimal("2.000001"),BigDecimal.ZERO,BigDecimal.ZERO,f.key());
            Thread.sleep(2200);
            var recent=f.deposit(f.approved("10"),"10");
            assertEquals(f.rateId,f.intake.snapshot(f.ownerId,old).getId()); assertEquals(rate.getId(),recent.getRateId());
            assertEquals(BillingPeriod.DAILY,f.intake.snapshot(f.ownerId,old).getPeriod());
            assertEquals(BillingPeriod.MONTHLY_30_DAY,f.intake.snapshot(f.ownerId,recent).getPeriod());
        }
    }
    @Test void committedInventorySurvivesARealApplicationRestart() throws Exception {
        Path database; String batch,owner;
        try (IntakeFixture f=new IntakeFixture()) { database=f.server.database; batch=f.deposit(f.approved("15.123"),"15.123").getId(); owner=f.ownerId; }
        var app=new org.springframework.boot.SpringApplication(bd.edu.diu.stockpilot.StockPilotApplication.class);
        app.setAdditionalProfiles("test");
        app.addInitializers(context->TestPropertyValues.of("stockpilot.database.path="+database,"stockpilot.database.target-version=4","server.port=0").applyTo(context));
        try (var restarted=app.run()) {
            var stored=restarted.getBean(IntakeService.class).batch(owner,batch);
            assertEquals(new BigDecimal("15.123"),stored.getRemainingKg()); assertEquals(stored.getDepositedAt(),stored.getBilledUntil());
            assertEquals(1,restarted.getBean(JdbcTemplate.class).queryForObject("SELECT COUNT(*) FROM stock_movements",Integer.class));
        }
    }
    @Test void deactivatedOperatorSessionCannotUseInventoryEndpoints() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            var client=f.client(f.staffEmail); f.accounts.changeStatus(f.server.adminId,f.staffId,AccountStatus.SUSPENDED,"Synthetic",f.key());
            assertEquals(401,client.get("/batches").statusCode());
            assertThrows(AccountException.class,()->f.intake.requests(f.staffId,new InventoryFilter(null,null,null,null,null,"",null,null,0,20)));
        }
    }
}
