package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.StockPilotException;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import bd.edu.diu.stockpilot.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class BillingMonitoringTest {
    private static final class Fixture implements AutoCloseable {
        final IntakeFixture f;
        final String batch;
        final StorageOperationsRepository repo;
        final BatchDomainLoader loader;
        final Clock clock;
        final BillingApplicationService billing;
        final QualityMonitoringService quality;
        Fixture() throws Exception {
            f=new IntakeFixture();
            new SchemaMigrationRunner(f.server.context.getBean(DataSource.class),true,5).migrate();
            batch=f.deposit(f.approved("10"),"10").getId();
            clock=Clock.fixed(f.intake.batch(f.ownerId,batch).getDepositedAt().plus(Duration.ofDays(15)),ZoneOffset.UTC);
            repo=f.server.context.getBean(StorageOperationsRepository.class); loader=f.server.context.getBean(BatchDomainLoader.class);
            var tx=f.server.context.getBean(TransactionTemplate.class);
            var operations=new RecordedOperations(tx,f.server.context.getBean(UserRepository.class),repo,clock);
            var catalog=f.server.context.getBean(CatalogRepository.class);
            billing=new BillingApplicationService(repo,catalog,f.accounts,f.intake,loader,operations,tx,clock);
            quality=new QualityMonitoringService(repo,catalog,f.accounts,f.intake,loader,operations,tx,clock,new QualityRiskPolicy(0,24));
        }
        String issued(String total) {
            var draft=billing.draft(f.managerId,f.ownerId,f.warehouseId,f.key()); String id=draft.get("id").toString();
            billing.addHandling(f.managerId,id,"Synthetic approved handling",new BigDecimal(total),f.key());
            billing.issue(f.managerId,id,f.key()); return id;
        }
        @Override public void close() { f.close(); }
    }
    @Test void dailyMonthlyRoundingAndPinnedRateUseRealPersistedCharges() throws Exception {
        try (Fixture t=new Fixture()) {
            var f=t.f;
            String monthlyRate=f.key();
            f.server.context.getBean(CatalogRepository.class).addRate(new StorageRate(monthlyRate,f.unitId,Instant.parse("2026-12-05T00:00:00Z"),
                    BillingPeriod.MONTHLY_30_DAY,new BigDecimal("12"),BigDecimal.ZERO,BigDecimal.ZERO));
            String monthly=f.deposit(f.approved("10"),"10").getId();
            // Identical elapsed duration is measured per real deposit, not by calendar month.
            Instant end=t.clock.instant();
            List<Map<String,Object>> invoices=t.billing.generate(f.managerId,f.warehouseId,end,f.key());
            assertEquals(1,invoices.size());
            assertEquals("18.52",t.repo.charges(t.batch).isEmpty() ? "missing" :
                    BigDecimal.valueOf(((Number)t.repo.charges(t.batch).get(0).get("amount_paisa")).longValue(),2).toPlainString());
            var stored=f.server.context.getBean(InventoryRepository.class).batch(monthly);
            var unit=f.server.context.getBean(CatalogRepository.class).unit(f.unitId).getDomain();
            StorageRate rate=f.server.context.getBean(CatalogRepository.class).rates(f.unitId).stream().filter(r->r.getId().equals(monthlyRate)).findFirst().orElseThrow();
            BigDecimal expected=new bd.edu.diu.stockpilot.service.BillingService().calculateCharge(unit,rate,stored.getRemainingKg(),stored.getDepositedAt(),end);
            assertEquals("60.00",expected.toPlainString());
            assertEquals(expected,BigDecimal.valueOf(((Number)t.repo.charges(monthly).get(0).get("amount_paisa")).longValue(),2));
            assertEquals(f.rateId,f.server.context.getBean(InventoryRepository.class).batch(t.batch).getRateId());
        }
    }
    @Test void duplicateBillingAndOverlappingCutoffCannotCreateExtraInvoice() throws Exception {
        try (Fixture t=new Fixture()) {
            String key=t.f.key();
            var one=t.billing.generate(t.f.managerId,t.f.warehouseId,t.clock.instant(),key);
            assertEquals(one,t.billing.generate(t.f.managerId,t.f.warehouseId,t.clock.instant(),key));
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->t.billing.generate(t.f.managerId,t.f.warehouseId,t.clock.instant(),t.f.key()));
            assertThrows(StockPilotException.class,()->t.billing.generate(t.f.managerId,t.f.warehouseId,t.clock.instant().minusSeconds(1),t.f.key()));
            assertEquals(1,t.f.jdbc.queryForObject("SELECT COUNT(*) FROM storage_charges",Integer.class));
            assertEquals(1,t.f.jdbc.queryForObject("SELECT COUNT(*) FROM invoices",Integer.class));
        }
    }
    @Test void partialFullPaymentsAndSummaryDistinguishCashFromRevenue() throws Exception {
        try (Fixture t=new Fixture()) {
            String id=t.issued("100.00");
            var partial=t.billing.pay(t.f.managerId,id,new BigDecimal("40"),"SYN-ONE",t.f.key());
            assertEquals("PARTIALLY_PAID",partial.get("paymentState")); assertEquals("60.00",partial.get("outstandingBdt"));
            var summary=t.billing.summary(t.f.ownerId,null);
            assertEquals("100.00",summary.get("issuedBdt")); assertEquals("40.00",summary.get("collectedBdt"));
            assertThrows(StockPilotException.class,()->t.billing.pay(t.f.managerId,id,new BigDecimal("61"),"OVER",t.f.key()));
            var paid=t.billing.pay(t.f.managerId,id,new BigDecimal("60"),"SYN-TWO",t.f.key());
            assertEquals("PAID",paid.get("paymentState")); assertEquals("0.00",paid.get("outstandingBdt"));
            assertEquals(0,t.f.jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE event='OUTSTANDING' AND resolved_at IS NULL",Integer.class));
        }
    }
    @Test void concurrentPaymentsCannotOverpayAndReferencesAreUnique() throws Exception {
        try (Fixture t=new Fixture()) {
            String id=t.issued("100.00"); ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
            try {
                List<Future<Boolean>> jobs=new ArrayList<>();
                for (int i=0;i<2;i++) { final String ref="SYN-"+i; jobs.add(pool.submit(()->{
                    start.await();
                    try { t.billing.pay(t.f.managerId,id,new BigDecimal("80"),ref,t.f.key()); return true; }
                    catch (StockPilotException expected) { return false; }
                })); }
                start.countDown(); assertNotEquals(jobs.get(0).get(15,TimeUnit.SECONDS),jobs.get(1).get(15,TimeUnit.SECONDS));
            } finally { pool.shutdownNow(); }
            assertEquals("80.00",t.billing.invoice(t.f.ownerId,id).get("paidBdt"));
            String other=t.issued("100");
            String used=t.repo.payments(id).get(0).get("receipt_reference").toString();
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->t.billing.pay(t.f.managerId,other,new BigDecimal("1"),used,t.f.key()));
        }
    }
    @Test void failedBillingAndPaymentAuditRollBackAllFinancialWrites() throws Exception {
        try (Fixture t=new Fixture()) {
            t.f.jdbc.execute("CREATE TRIGGER synthetic_billing_abort BEFORE INSERT ON audit_events WHEN NEW.operation='P07_BILLING_RUN' BEGIN SELECT RAISE(ABORT,'Synthetic rollback'); END;");
            Instant before=t.f.server.context.getBean(InventoryRepository.class).batch(t.batch).getBilledUntil();
            assertThrows(org.springframework.dao.DataAccessException.class,()->t.billing.generate(t.f.managerId,t.f.warehouseId,t.clock.instant(),t.f.key()));
            assertEquals(before,t.f.server.context.getBean(InventoryRepository.class).batch(t.batch).getBilledUntil());
            for (String table:List.of("billing_runs","storage_charges","invoices","invoice_items","notifications")) { assertEquals(0,t.f.jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)); }
            String id=t.issued("10");
            t.f.jdbc.execute("CREATE TRIGGER synthetic_payment_abort BEFORE INSERT ON audit_events WHEN NEW.operation='P07_PAYMENT' BEGIN SELECT RAISE(ABORT,'Synthetic rollback'); END;");
            assertThrows(org.springframework.dao.DataAccessException.class,()->t.billing.pay(t.f.managerId,id,new BigDecimal("5"),"SYN-ROLLBACK",t.f.key()));
            assertEquals("0.00",t.billing.invoice(t.f.ownerId,id).get("paidBdt"));
        }
    }
    @Test void observationsNeverDeductStockAndRiskNotificationIsExplainable() throws Exception {
        try (Fixture t=new Fixture()) {
            assertEquals("INSUFFICIENT_DATA",t.quality.risk(t.f.ownerId,t.batch).get("level"));
            t.quality.check(t.f.managerId,t.batch,t.f.key());
            long before=t.repo.unreadCount(t.f.ownerId);
            t.quality.check(t.f.managerId,t.batch,t.f.key()); assertEquals(before,t.repo.unreadCount(t.f.ownerId));
            var risk=t.quality.inspect(t.f.staffId,t.batch,ProductCondition.AT_RISK,new BigDecimal("8"),5,new BigDecimal("2.125"),
                    LocalDate.now(t.clock.withZone(ZoneId.of("Asia/Dhaka"))),"Synthetic observed deterioration",t.f.key());
            assertEquals("HIGH",risk.get("level")); assertEquals(false,risk.get("stockDeducted"));
            assertEquals(new BigDecimal("10.000"),t.f.intake.batch(t.f.ownerId,t.batch).getRemainingKg());
            assertEquals(1,t.f.jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements",Integer.class));
            assertEquals(0,t.f.jdbc.queryForObject("SELECT COUNT(*) FROM storage_charges",Integer.class));
            assertThrows(IllegalArgumentException.class,()->t.quality.inspect(t.f.staffId,t.batch,ProductCondition.GOOD,BigDecimal.TEN,5,new BigDecimal("11"),null,"Synthetic",t.f.key()));
            assertThrows(org.springframework.dao.DataAccessException.class,()->t.f.jdbc.update("DELETE FROM quality_inspections"));
        }
    }
    @Test void privateFinanceAndNotificationsRequireActualOwnership() throws Exception {
        try (Fixture t=new Fixture()) {
            String id=t.issued("10");
            assertThrows(AccountException.class,()->t.billing.invoice(t.f.staffId,id));
            var other=t.f.accounts.register(t.f.email(),HttpTestServer.TEST_PASSWORD,"Synthetic",Role.TRADER,"Synthetic","Synthetic");
            t.f.accounts.changeStatus(t.f.server.adminId,other.getId(),AccountStatus.ACTIVE,"Synthetic",t.f.key());
            assertThrows(AccountException.class,()->t.billing.invoice(other.getId(),id));
            assertThrows(AccountException.class,()->t.billing.pay(t.f.ownerId,id,BigDecimal.ONE,"SYN",t.f.key()));
            String notice=t.f.jdbc.queryForObject("SELECT id FROM notifications WHERE recipient_id=? LIMIT 1",String.class,t.f.ownerId);
            assertThrows(AccountException.class,()->t.quality.markRead(other.getId(),notice,t.f.key()));
            t.quality.markRead(t.f.ownerId,notice,t.f.key());
            assertNotNull(t.f.jdbc.queryForObject("SELECT read_at FROM notifications WHERE id=?",String.class,notice));
        }
    }
    @Test void v005UpgradeAndActualHttpFinancialFlowWorkWithoutRegressionRun() throws Exception {
        try (Fixture t=new Fixture()) {
            assertEquals(5,t.f.jdbc.queryForObject("SELECT MAX(version) FROM schema_migrations",Integer.class));
            var manager=t.f.client(t.f.managerEmail); var owner=t.f.client(t.f.ownerEmail);
            var created=manager.mutate("POST","/invoices",Map.of("ownerId",t.f.ownerId,"warehouseId",t.f.warehouseId));
            assertEquals(201,created.statusCode(),created.body()); String id=t.f.server.json.readTree(created.body()).get("id").asText();
            assertEquals(200,manager.mutate("POST","/invoices/"+id+"/items",Map.of("description","Synthetic handling","handlingAmountBdt","10.00")).statusCode());
            assertEquals(200,manager.mutate("POST","/invoices/"+id+"/issue",null).statusCode());
            assertEquals(200,manager.mutate("POST","/invoices/"+id+"/payments",Map.of("amountBdt","4.00","receiptReference","HTTP-SYN")).statusCode());
            assertEquals(200,owner.get("/invoices/"+id).statusCode()); assertEquals(200,owner.get("/notifications").statusCode());
            assertEquals(403,owner.request("POST","/invoices/"+id+"/payments",Map.of("amountBdt","1","receiptReference","DENIED"),false,null,t.f.key()).statusCode());
        }
    }
}
