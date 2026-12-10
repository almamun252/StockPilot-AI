package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import bd.edu.diu.stockpilot.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class WithdrawalSalesTest {
    private static BigDecimal n(String value) { return new BigDecimal(value); }
    private static final class TestClock extends Clock {
        private Instant now;
        TestClock(Instant now) { this.now=now; }
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
        void days(int days) { now=now.plus(Duration.ofDays(days)); }
    }
    private static final class Fixture implements AutoCloseable {
        final IntakeFixture f=new IntakeFixture();
        final String batch;
        final TestClock clock;
        final WithdrawalSalesService service;
        final BillingApplicationService billing;
        final StorageOperationsRepository storage;
        final BatchDomainLoader loader;
        Fixture() throws Exception {
            new SchemaMigrationRunner(f.server.context.getBean(DataSource.class),true,6).migrate();
            batch=f.deposit(f.approved("10"),"10").getId();
            clock=new TestClock(f.intake.batch(f.ownerId,batch).getDepositedAt().plus(Duration.ofDays(1)));
            var context=f.server.context; var tx=context.getBean(TransactionTemplate.class); storage=context.getBean(StorageOperationsRepository.class);
            var operations=new RecordedOperations(tx,context.getBean(UserRepository.class),storage,clock);
            var catalog=context.getBean(CatalogRepository.class); loader=context.getBean(BatchDomainLoader.class);
            service=new WithdrawalSalesService(context.getBean(ReleaseSalesRepository.class),storage,catalog,f.accounts,f.intake,loader,operations,tx,clock);
            billing=new BillingApplicationService(storage,catalog,f.accounts,f.intake,loader,operations,tx,clock);
        }
        String request(String qty) { return service.request(f.ownerId,batch,n(qty),f.key()).get("id").toString(); }
        String approved(String qty) { String w=request(qty); service.decide(f.managerId,w,"APPROVE",null,f.key()); return w; }
        String match() { return "\""+f.intake.batch(f.ownerId,batch).getVersion()+"\""; }
        String release(String qty) { return service.release(f.staffId,approved(qty),n(qty),match(),f.key(),false).get("id").toString(); }
        Map<String,Object> sale(String release,String qty,String revenue,String key) { return service.sell(f.ownerId,release,n(qty),n(revenue),n("1.00"),n("0.00"),clock.instant(),"Synthetic buyer",key); }
        long count(String table) { return f.jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Long.class); }
        public void close() { f.close(); }
    }
    @Test void partialThenFullReleasePreservesCapacitySegmentsAndInvoiceClaims() throws Exception {
        try (Fixture t=new Fixture()) {
            var f=t.f; String request=t.approved("4");
            assertEquals(n("10.000"),f.intake.batch(f.ownerId,t.batch).getRemainingKg());
            assertEquals(n("10.000"),f.server.context.getBean(CatalogRepository.class).unit(f.unitId).getOccupiedKg());
            assertEquals(false,t.service.preview(f.ownerId,request).get("releaseRequiresPayment"));
            t.service.release(f.staffId,request,n("4"),t.match(),f.key(),false);
            assertEquals(n("6.000"),f.intake.batch(f.ownerId,t.batch).getRemainingKg());
            assertEquals(n("6.000"),f.server.context.getBean(CatalogRepository.class).unit(f.unitId).getOccupiedKg());
            assertEquals(10000L,((Number)t.storage.charges(t.batch).get(0).get("quantity_grams")).longValue());
            t.clock.days(1); t.release("6");
            assertEquals(n("0.000"),f.intake.batch(f.ownerId,t.batch).getRemainingKg());
            assertEquals(6000L,((Number)t.storage.charges(t.batch).get(1).get("quantity_grams")).longValue());
            t.clock.days(1); assertEquals("0.00",new bd.edu.diu.stockpilot.service.BillingService().estimate(t.loader.batch(t.batch).getBatch(),t.clock.instant()).toPlainString());
            var invoices=t.billing.generate(f.managerId,f.warehouseId,t.clock.instant(),f.key()); assertEquals(1,invoices.size());
            assertEquals(2,t.storage.items(invoices.get(0).get("id").toString()).size());
            assertEquals(2,t.count("storage_charges")); t.clock.days(1);
            assertTrue(t.billing.generate(f.managerId,f.warehouseId,t.clock.instant(),f.key()).isEmpty());
            assertEquals(3,t.count("stock_movements"));
            var filter=new bd.edu.diu.stockpilot.application.inventory.InventoryFilter(null,null,null,null,null,null,null,null,0,20);
            assertEquals(3,f.server.context.getBean(InventoryRepository.class).movements(f.ownerId,true,filter).getTotal());
        }
    }
    @Test void saleAllocatesResidualCostsWithoutReducingStockAgain() throws Exception {
        try (Fixture t=new Fixture()) {
            String release=t.release("4"); String key=t.f.key(); var first=t.sale(release,"1","30.00",key);
            assertEquals(first,t.sale(release,"1","30.00",key));
            var second=t.sale(release,"3","90.00",t.f.key());
            assertEquals(n("40.00"),n(first.get("initialCostBdt").toString()).add(n(second.get("initialCostBdt").toString())));
            assertEquals("77.51",t.service.summary(t.f.ownerId,null).get("realizedProfitBdt"));
            assertEquals(n("6.000"),t.f.intake.batch(t.f.ownerId,t.batch).getRemainingKg());
            assertEquals("0.000",t.service.release(t.f.ownerId,release).get("eligibleUnsoldKg"));
            assertThrows(RuntimeException.class,()->t.sale(release,"0.001","1",t.f.key())); assertEquals(2,t.count("sales_transactions"));
        }
    }
    @Test void concurrentAndDuplicateReleasesHaveOnePhysicalEffect() throws Exception {
        try (Fixture t=new Fixture()) {
            String request=t.approved("6"),other=t.approved("6"),match=t.match(),key=t.f.key();
            ExecutorService pool=Executors.newFixedThreadPool(2);
            try {
                Callable<Boolean> one=()->{ try { t.service.release(t.f.staffId,request,n("6"),match,key,false); return true; } catch(RuntimeException ex) { return false; } };
                Callable<Boolean> two=()->{ try { t.service.release(t.f.staffId,other,n("6"),match,t.f.key(),false); return true; } catch(RuntimeException ex) { return false; } };
                var results=pool.invokeAll(List.of(one,two)); assertNotEquals(results.get(0).get(),results.get(1).get());
            } finally { pool.shutdownNow(); }
            assertEquals(1,t.count("stock_releases")); assertEquals(n("4.000"),t.f.intake.batch(t.f.ownerId,t.batch).getRemainingKg());
            String winning=t.f.jdbc.queryForObject("SELECT withdrawal_id FROM stock_releases",String.class);
            if (winning.equals(request)) { t.service.release(t.f.staffId,request,n("6"),match,key,false); }
            assertEquals(1,t.count("stock_releases"));
            String losing=winning.equals(request) ? other : request;
            assertThrows(StaleBatchException.class,()->t.service.release(t.f.staffId,losing,n("6"),match,t.f.key(),false));
        }
    }
    @Test void ownerConfirmedDirectSaleIsAtomicAndCannotBypassRelease() throws Exception {
        try (Fixture t=new Fixture()) {
            String request=t.approved("3");
            t.service.intent(t.f.ownerId,request,n("60"),n("1"),n("2"),"Synthetic direct buyer",t.f.key());
            assertThrows(AccountException.class,()->t.service.release(t.f.staffId,request,n("3"),t.match(),t.f.key(),false));
            String key=t.f.key(),match=t.match(); var release=t.service.release(t.f.staffId,request,n("3"),match,key,true);
            assertEquals(release,t.service.release(t.f.staffId,request,n("3"),match,key,true));
            assertEquals("EXECUTED",t.service.withdrawal(t.f.ownerId,request).get("status"));
            assertEquals(1,t.count("sales_transactions")); assertEquals(n("7.000"),t.f.intake.batch(t.f.ownerId,t.batch).getRemainingKg());
            assertFalse(release.containsKey("sales")); assertEquals("26.63",t.service.summary(t.f.ownerId,null).get("realizedProfitBdt"));
        }
    }
    @Test void authorizationAndRequestTransitionsProtectCustomerFinancialData() throws Exception {
        try (Fixture t=new Fixture()) {
            var f=t.f; String other=f.accounts.register(f.email(),HttpTestServer.TEST_PASSWORD,"Other farmer",Role.FARMER,"Synthetic","Synthetic").getId();
            f.accounts.changeStatus(f.server.adminId,other,AccountStatus.ACTIVE,"Synthetic",f.key());
            String request=t.request("2");
            assertThrows(AccountException.class,()->t.service.withdrawal(other,request));
            assertThrows(AccountException.class,()->t.service.decide(f.staffId,request,"APPROVE",null,f.key()));
            t.service.decide(f.managerId,request,"REJECT","Rejected synthetic quantity",f.key());
            assertThrows(AccountException.class,()->t.service.decide(f.ownerId,request,"CANCEL",null,f.key()));
            String cancel=t.approved("2"); t.service.decide(f.ownerId,cancel,"CANCEL",null,f.key());
            assertThrows(AccountException.class,()->t.service.release(f.staffId,cancel,n("2"),t.match(),f.key(),false));
            String release=t.release("2"); var sale=t.sale(release,"1","30",f.key());
            assertThrows(AccountException.class,()->t.service.sell(other,release,n("1"),n("30"),n("0"),n("0"),t.clock.instant(),"Synthetic",f.key()));
            assertThrows(AccountException.class,()->t.service.sale(f.staffId,sale.get("id").toString()));
            assertThrows(AccountException.class,()->t.service.summary(f.server.adminId,null));
            assertEquals(1,t.service.list(f.ownerId,"sales",f.warehouseId,t.batch,null,0,1).size());
            assertTrue(t.service.list(other,"sales",null,null,null,0,20).isEmpty());
        }
    }
    @Test void auditFailureRollsBackReleaseBillingMovementAndReceipt() throws Exception {
        try (Fixture t=new Fixture()) {
            String request=t.approved("4"); long audits=t.count("audit_events"),receipts=t.count("idempotency_requests");
            t.f.jdbc.execute("CREATE TRIGGER synthetic_release_failure BEFORE INSERT ON audit_events WHEN NEW.operation='P08_RELEASE' BEGIN SELECT RAISE(ABORT,'Synthetic failure'); END");
            assertThrows(RuntimeException.class,()->t.service.release(t.f.staffId,request,n("4"),t.match(),t.f.key(),false));
            assertEquals(0,t.count("stock_releases")); assertEquals(0,t.count("storage_charges")); assertEquals(1,t.count("stock_movements"));
            assertEquals(audits,t.count("audit_events")); assertEquals(receipts,t.count("idempotency_requests"));
            assertEquals(n("10.000"),t.f.intake.batch(t.f.ownerId,t.batch).getRemainingKg()); assertEquals("APPROVED",t.service.withdrawal(t.f.ownerId,request).get("status"));
            t.f.jdbc.execute("DROP TRIGGER synthetic_release_failure");
            t.service.intent(t.f.ownerId,request,n("40"),n("1"),n("0"),"Synthetic",t.f.key());
            t.f.jdbc.execute("CREATE TRIGGER synthetic_direct_failure BEFORE INSERT ON audit_events WHEN NEW.operation='P08_DIRECT_RELEASE' BEGIN SELECT RAISE(ABORT,'Synthetic failure'); END");
            assertThrows(RuntimeException.class,()->t.service.release(t.f.staffId,request,n("4"),t.match(),t.f.key(),true));
            assertEquals(0,t.count("stock_releases")); assertEquals(0,t.count("sales_transactions")); assertEquals(0,t.count("storage_charges"));
            assertEquals("PENDING",t.f.jdbc.queryForObject("SELECT status FROM sale_intents",String.class));
        }
    }
    @Test void issuedBillingIsNotChargedAgainAndHandlingUncertaintyIsExplicit() throws Exception {
        try (Fixture t=new Fixture()) {
            var f=t.f; var old=t.billing.generate(f.managerId,f.warehouseId,t.clock.instant(),f.key()).get(0);
            t.billing.pay(f.managerId,old.get("id").toString(),n(old.get("totalBdt").toString()),"Synthetic receipt",f.key());
            t.clock.days(1); String request=t.approved("10"); var preview=t.service.preview(f.ownerId,request);
            assertEquals("0.00",preview.get("ownerWarehouseOutstandingBdt")); assertEquals("1.23",preview.get("accruedUnbilledStorageBdt"));
            var release=t.service.release(f.staffId,request,n("10"),t.match(),f.key(),false); t.sale(release.get("id").toString(),"10","150",f.key());
            var next=t.billing.generate(f.managerId,f.warehouseId,t.clock.instant(),f.key()); assertEquals(1,next.size()); assertEquals(1,t.storage.items(next.get(0).get("id").toString()).size());
            var draft=t.billing.draft(f.managerId,f.ownerId,f.warehouseId,f.key()); String id=draft.get("id").toString();
            t.billing.addHandling(f.managerId,id,"Approved owner-level fee",n("2"),f.key()); t.billing.issue(f.managerId,id,f.key());
            var summary=t.service.summary(f.ownerId,null); assertNull(summary.get("realizedProfitBdt")); assertEquals("HANDLING_ALLOCATION_PENDING",summary.get("costCompleteness"));
            assertEquals("2.00",summary.get("unallocatedOwnerHandlingBdt"));
        }
    }
    @Test void populatedV005UpgradePreservesFinancialAndInventoryHistory() throws Exception {
        try (IntakeFixture f=new IntakeFixture()) {
            var data=f.server.context.getBean(DataSource.class); new SchemaMigrationRunner(data,true,5).migrate();
            String batch=f.deposit(f.approved("10"),"10").getId();
            var billing=f.server.context.getBean(BillingApplicationService.class);
            String invoice=billing.draft(f.managerId,f.ownerId,f.warehouseId,f.key()).get("id").toString();
            billing.addHandling(f.managerId,invoice,"Synthetic approved handling",n("2"),f.key()); billing.issue(f.managerId,invoice,f.key());
            billing.pay(f.managerId,invoice,n("1"),"Synthetic preserved receipt",f.key());
            var oldMigrations=f.jdbc.queryForList("SELECT * FROM schema_migrations ORDER BY version");
            var oldMovements=f.jdbc.queryForList("SELECT * FROM stock_movements");
            var oldPayments=f.jdbc.queryForList("SELECT * FROM invoice_payments");
            new SchemaMigrationRunner(data,true,6).migrate();
            assertEquals(oldMigrations,f.jdbc.queryForList("SELECT * FROM schema_migrations WHERE version<=5 ORDER BY version"));
            assertEquals(oldMovements,f.jdbc.queryForList("SELECT * FROM stock_movements"));
            assertEquals(oldPayments,f.jdbc.queryForList("SELECT * FROM invoice_payments"));
            assertEquals("1.00",billing.invoice(f.ownerId,invoice).get("outstandingBdt"));
            assertEquals(n("10.000"),f.intake.batch(f.ownerId,batch).getRemainingKg());
            assertTrue(f.jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
        }
    }
    @Test void httpWithdrawalToSaleEnforcesCsrfVersionAndDtoAllowlist() throws Exception {
        try (Fixture t=new Fixture()) {
            var f=t.f; var customer=f.client(f.ownerEmail); var manager=f.client(f.managerEmail); var staff=f.client(f.staffEmail);
            var response=customer.mutate("POST","/withdrawals",Map.of("batchId",t.batch,"quantityKg","2")); assertEquals(201,response.statusCode(),response.body());
            String request=f.server.json.readTree(response.body()).get("id").asText();
            assertEquals(200,manager.mutate("POST","/withdrawals/"+request+"/approve",null).statusCode());
            assertEquals(428,staff.mutate("POST","/withdrawals/"+request+"/release",Map.of("quantityKg","2")).statusCode());
            HttpRequest releaseRequest=HttpRequest.newBuilder(URI.create(f.server.base+"/withdrawals/"+request+"/release")).header(staff.header,staff.csrf)
                    .header("Idempotency-Key",f.key()).header("If-Match",t.match()).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{\"quantityKg\":\"2\"}")).build();
            var released=staff.http.send(releaseRequest,HttpResponse.BodyHandlers.ofString()); assertEquals(200,released.statusCode(),released.body());
            String release=f.server.json.readTree(released.body()).get("id").asText();
            Map<String,Object> body=new HashMap<>(Map.of("releaseId",release,"quantityKg","1","revenueBdt","30","transportBdt","0","otherCostBdt","0","buyerReference","Synthetic buyer","soldAt",Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()));
            assertEquals(403,customer.request("POST","/sales",body,false,null,f.key()).statusCode());
            body.put("ownerId",f.ownerId); assertEquals(400,customer.mutate("POST","/sales",body).statusCode()); body.remove("ownerId");
            var sale=customer.mutate("POST","/sales",body); assertEquals(201,sale.statusCode(),sale.body());
            assertEquals(n("8.000"),f.intake.batch(f.ownerId,t.batch).getRemainingKg());
            assertEquals(200,customer.get("/sales-summary").statusCode());
        }
    }
}
