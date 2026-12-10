package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.config.DatabaseConfiguration;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.*;
import bd.edu.diu.stockpilot.repository.CatalogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CatalogPersistenceTest {
    private DataSource source(Path file) throws Exception {
        StandardEnvironment environment=new StandardEnvironment();
        TestPropertyValues.of("stockpilot.database.path="+file,"stockpilot.database.allow-create=true").applyTo(environment);
        return new DatabaseConfiguration().dataSource(environment);
    }
    @Test void upgradesRealPhase04SchemaWithoutChangingAccountsOrAudits() throws Exception {
        Path root=Path.of("target/test-databases"); Files.createDirectories(root);
        Path file=Files.createTempDirectory(root,"upgrade-").resolve("accounts.sqlite3").toAbsolutePath();
        DataSource source=source(file); new SchemaMigrationRunner(source,true).migrate();
        JdbcTemplate jdbc=new JdbcTemplate(source); String user=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO users(id,email,display_name,password_hash,role,status,created_at) VALUES (?,?,?,?,?,?,?)",
                user,"upgrade@example.invalid","Synthetic","synthetic-database-fixture-hash","SYSTEM_ADMIN","ACTIVE","2026-12-10T00:00:00Z");
        jdbc.update("INSERT INTO audit_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),user,"ADMIN_BOOTSTRAPPED","USER",user,
                "2026-12-10T00:00:00Z",UUID.randomUUID().toString(),"Synthetic");
        List<Map<String,Object>> before=jdbc.queryForList("SELECT * FROM users");
        List<Map<String,Object>> checksums=jdbc.queryForList("SELECT version,checksum FROM schema_migrations ORDER BY version");
        new SchemaMigrationRunner(source,true,3).migrate();
        assertEquals(before,jdbc.queryForList("SELECT * FROM users"));
        assertEquals(checksums,jdbc.queryForList("SELECT version,checksum FROM schema_migrations WHERE version<=2 ORDER BY version"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM audit_events",Integer.class));
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM schema_migrations",Integer.class));
        assertEquals(12,jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name NOT LIKE 'sqlite_%'",Integer.class));
        new SchemaMigrationRunner(source,false,3).migrate();
        assertThrows(IllegalStateException.class,()->new SchemaMigrationRunner(source,false).migrate());
    }
    @Test void appliedCatalogChecksumTamperingIsRejected() throws Exception {
        Path root=Path.of("target/test-databases"); Files.createDirectories(root);
        DataSource source=source(Files.createTempDirectory(root,"checksum-").resolve("db.sqlite3").toAbsolutePath());
        new SchemaMigrationRunner(source,true,3).migrate();
        new JdbcTemplate(source).update("UPDATE schema_migrations SET checksum='tampered' WHERE version=3");
        assertThrows(IllegalStateException.class,()->new SchemaMigrationRunner(source,true,3).migrate());
    }
    @Test void catalogPersistsAcrossApplicationRestart() throws Exception {
        Path file; String category;
        try (HttpTestServer first=new HttpTestServer()) {
            file=first.database;
            category=first.context.getBean(CatalogService.class).saveCategory(first.adminId,null,"Restart fixture","Synthetic",true,UUID.randomUUID().toString()).getDomain().getId();
        }
        // Start a second real application against the same ignored test DB, without bootstrap/reset.
        var application=new org.springframework.boot.SpringApplication(bd.edu.diu.stockpilot.StockPilotApplication.class);
        application.setAdditionalProfiles("test");
        application.addInitializers(context->TestPropertyValues.of("stockpilot.database.path="+file,"server.port=0").applyTo(context));
        try (var restarted=application.run()) {
            assertEquals("Restart fixture",restarted.getBean(CatalogRepository.class).category(category).getDomain().getName());
            assertEquals(1,restarted.getBean(JdbcTemplate.class).queryForObject("SELECT COUNT(*) FROM users WHERE role='SYSTEM_ADMIN'",Integer.class));
        }
    }
    @Test void auditFailureRollsBackSuccessfulCatalogAndReceiptWrites() throws Exception {
        try (HttpTestServer server=new HttpTestServer()) {
            JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class); String key=UUID.randomUUID().toString();
            jdbc.execute("CREATE TRIGGER synthetic_audit_failure BEFORE INSERT ON audit_events BEGIN SELECT RAISE(ABORT,'Synthetic rollback fixture'); END;");
            assertThrows(org.springframework.dao.DataAccessException.class,()->server.context.getBean(CatalogService.class)
                    .saveCategory(server.adminId,null,"Rollback fixture","Synthetic",true,key));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM product_categories WHERE name='Rollback fixture'",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM idempotency_requests WHERE request_key=?",Integer.class,key));
        }
    }
    @Test void futureHistoryGuardsPreventDestructiveProductAndUnitChanges() throws Exception {
        try (HttpTestServer server=new HttpTestServer()) {
            CatalogService service=server.context.getBean(CatalogService.class);
            CatalogRepository catalog=server.context.getBean(CatalogRepository.class);
            JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class);
            String actor=server.adminId;
            var category=service.saveCategory(actor,null,"History fixture","Synthetic",true,key());
            var product=service.saveProduct(actor,null,"Historical product",category.getDomain().getId(),"Synthetic","KG",10,
                    new BigDecimal("0"),new BigDecimal("30"),false,Set.of(StorageType.GENERAL),true,key());
            var warehouse=service.saveWarehouse(actor,null,actor,"Historical facility","Synthetic","Synthetic",true,key());
            var unit=service.saveUnit(actor,null,"HISTORY",StorageType.GENERAL,new BigDecimal("100"),warehouse.getDomain().getId(),
                    new BigDecimal("5"),new BigDecimal("10"),false,true,key());
            // Test-only future-reference fixtures. No production stock schema or workflow is introduced.
            jdbc.execute("CREATE TABLE storage_requests(id TEXT PRIMARY KEY,product_id TEXT REFERENCES products(id))");
            jdbc.execute("CREATE TABLE storage_batches(id TEXT PRIMARY KEY,storage_unit_id TEXT REFERENCES storage_units(id),remaining_grams INTEGER)");
            jdbc.update("INSERT INTO storage_requests VALUES (?,?)",key(),product.getDomain().getId());
            jdbc.update("INSERT INTO storage_batches VALUES (?,?,?)",key(),unit.getDomain().getId(),50000);
            assertEquals(new BigDecimal("50.000"),catalog.unit(unit.getDomain().getId()).getOccupiedKg());
            assertThrows(AccountException.class,()->service.saveProduct(actor,product.getDomain().getId(),"Changed historical product",category.getDomain().getId(),
                    "Synthetic","KG",10,BigDecimal.ZERO,new BigDecimal("30"),false,Set.of(StorageType.GENERAL),true,key()));
            assertThrows(AccountException.class,()->service.saveUnit(actor,unit.getDomain().getId(),"HISTORY",StorageType.GENERAL,new BigDecimal("49"),
                    warehouse.getDomain().getId(),new BigDecimal("5"),new BigDecimal("10"),false,true,key()));
            assertThrows(AccountException.class,()->service.assignUnit(actor,unit.getDomain().getId(),null,key()));
            assertThrows(AccountException.class,()->service.status(actor,"unit",unit.getDomain().getId(),false,key()));
            assertThrows(AccountException.class,()->service.status(actor,"warehouse",warehouse.getDomain().getId(),false,key()));
            jdbc.update("UPDATE storage_batches SET remaining_grams=0");
            assertThrows(AccountException.class,()->service.assignUnit(actor,unit.getDomain().getId(),null,key()));
            assertNotNull(catalog.product(product.getDomain().getId()));
        }
    }
    @Test void deactivatedManagerCannotKeepUsingManagementRoutes() throws Exception {
        try (HttpTestServer server=new HttpTestServer()) {
            AccountService accounts=server.context.getBean(AccountService.class);
            var manager=accounts.createPrivileged(server.adminId,"suspended@example.invalid",HttpTestServer.TEST_PASSWORD,"Synthetic",Role.WAREHOUSE_MANAGER);
            var client=server.client(); assertEquals(200,client.login(manager.getEmail(),HttpTestServer.TEST_PASSWORD).statusCode());
            accounts.changeStatus(server.adminId,manager.getId(),AccountStatus.SUSPENDED,"Synthetic test",key());
            assertEquals(401,client.get("/warehouses").statusCode());
        }
    }
    private String key() { return UUID.randomUUID().toString(); }
}
