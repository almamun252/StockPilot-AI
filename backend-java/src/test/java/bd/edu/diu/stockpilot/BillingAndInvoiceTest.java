package bd.edu.diu.stockpilot;

import bd.edu.diu.stockpilot.demo.DemoData;
import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static bd.edu.diu.stockpilot.demo.DemoData.*;
import static org.junit.jupiter.api.Assertions.*;

class BillingAndInvoiceTest {
    @Test void approvedPartialWithdrawalExampleTotals2100() {
        DemoData data = new DemoData();
        data.inventory.release(id("r1"), data.withdrawal("one","400",day(3)),data.staff,day(3));
        data.inventory.release(id("r2"), data.withdrawal("two","600",day(5)),data.staff,day(5));
        assertEquals(number("1500.00"),data.batch.getCharges().get(0).getAmount());
        assertEquals(number("600.00"),data.batch.getCharges().get(1).getAmount());
        assertEquals(data.batch.getCharges().get(0).getEnd(),data.batch.getCharges().get(1).getStart());
    }
    @Test void monthlyMeansThirtyElapsedDays() {
        DemoData data = new DemoData();
        StorageRate monthly = new StorageRate(id("month"),data.unit.getId(),START,BillingPeriod.MONTHLY_30_DAY,number("12"),BigDecimal.ZERO,BigDecimal.ZERO);
        assertEquals(number("600.00"),data.billing.calculateCharge(data.unit,monthly,number("100"),START,day(15)));
    }
    @Test void fractionalDayUsesElapsedSecondsAndHalfUpRounding() {
        DemoData data = new DemoData();
        assertEquals(number("250.00"),data.billing.calculateCharge(data.unit,data.batch.getRate(),number("1000"),START,START.plusSeconds(43200)));
        StorageRate tiny = new StorageRate(id("tiny"),data.unit.getId(),START,BillingPeriod.DAILY,number("0.005"),BigDecimal.ZERO,BigDecimal.ZERO);
        assertEquals(number("0.01"),data.billing.calculateCharge(data.unit,tiny,number("1"),START,day(1)));
    }
    @Test void invalidRatesCurrencyAndPrecisionAreRejected() {
        DemoData data = new DemoData();
        assertThrows(IllegalArgumentException.class, () -> new StorageRate(id("neg"),data.unit.getId(),START,BillingPeriod.DAILY,number("-1"),BigDecimal.ZERO,BigDecimal.ZERO));
        assertThrows(ArithmeticException.class, () -> new StorageRate(id("precision"),data.unit.getId(),START,BillingPeriod.DAILY,number("0.0000001"),BigDecimal.ZERO,BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new StorageRate(id("currency"),data.unit.getId(),START,BillingPeriod.DAILY,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,"USD"));
    }
    @Test void constructorOverloadsProduceEquivalentBdtTerms() {
        DemoData data = new DemoData();
        StorageRate explicit = new StorageRate(id("explicit"),data.unit.getId(),START,BillingPeriod.DAILY,number("0.50"),BigDecimal.ZERO,BigDecimal.ZERO,"BDT");
        assertEquals(data.batch.getRate().getCurrency(),explicit.getCurrency());
        assertEquals(data.batch.getRate().getBaseRate(),explicit.getBaseRate());
    }
    @Test void subtypeOverridesSelectOnlyApplicableSurcharge() {
        StorageUnit[] units = {
            new GeneralStorage(id("g"),number("100"),conditions("20","25",false)),
            new ColdStorage(id("f"),number("100"),conditions("-25","-18",false)),
            new RefrigeratedStorage(id("c"),number("100"),conditions("2","8",false)),
            new VentilatedStorage(id("v"),number("100"),conditions("20","25",true))
        };
        String[] expected = {"0.500000","0.700000","0.700000","0.600000"};
        for (int i=0;i<units.length;i++) {
            StorageRate rate = new StorageRate(id("rate"+i),units[i].getId(),START,BillingPeriod.DAILY,number("0.5"),number("0.2"),number("0.1"));
            assertEquals(number(expected[i]),units[i].effectiveRate(rate));
        }
    }
    @Test void rateChangesAffectNewIntakesNotOldSnapshot() {
        DemoData data = new DemoData();
        StorageRate original = data.batch.getRate();
        data.unit.registerRate(new StorageRate(id("new-rate"),data.unit.getId(),day(1),BillingPeriod.DAILY,number("0.60"),BigDecimal.ZERO,BigDecimal.ZERO));
        assertSame(original,data.batch.getRate());
        assertEquals(number("1500.00"),data.billing.estimate(data.batch,day(3)));
        StorageRequest request=data.request("new",data.trader,data.product,"10",day(2));
        StorageBatch next=data.inventory.deposit(id("next"),new StockDeposit(id("next-dep"),request,number("10"),BigDecimal.ZERO,data.staff,day(2)),data.unit,java.time.LocalDate.of(2026,12,31));
        assertEquals(number("0.600000"),next.getRate().getBaseRate());
    }
    @Test void estimateOverloadsArePureAndExplicit() {
        DemoData data = new DemoData();
        assertEquals(number("1500.00"),data.billing.estimate(data.batch,day(3)));
        assertEquals(number("1505.00"),data.billing.estimate(data.batch,day(3),number("5")));
        assertTrue(data.batch.getCharges().isEmpty());
        assertEquals(START,data.batch.getBilledUntil());
    }
    @Test void identicalCutoffDoesNotCreateDuplicateCharge() {
        DemoData data = new DemoData();
        data.batch.closeCharge(day(1),data.billing);
        assertTrue(data.batch.closeCharge(day(1),data.billing).isEmpty());
        assertEquals(1,data.batch.getCharges().size());
        assertThrows(InvalidTransactionException.class, () -> data.batch.closeCharge(START,data.billing));
    }
    @Test void invoiceCompositionAndPaymentBalancesAreControlled() {
        DemoData data = new DemoData();
        StorageCharge charge=data.batch.closeCharge(day(3),data.billing).orElseThrow();
        Invoice invoice=new Invoice(id("invoice"),data.farmer,data.warehouse);
        InvoiceItem item=invoice.addStorageCharge(charge);
        assertEquals(invoice.getId(),item.getInvoiceId());
        assertThrows(UnsupportedOperationException.class, () -> invoice.getItems().clear());
        invoice.issue(data.manager,day(3));
        invoice.recordPayment(id("pay"),number("1000"),"receipt",data.manager,day(3));
        assertEquals(number("500.00"),invoice.outstanding());
        assertEquals("PARTIALLY_PAID",invoice.getPaymentState());
        assertThrows(InvalidTransactionException.class, () -> invoice.addHandlingCharge("Late change",number("1")));
        assertThrows(InvalidTransactionException.class, () -> invoice.recordPayment(id("extra"),number("501"),"receipt2",data.manager,day(3)));
    }
    @Test void sameChargeCannotBelongToTwoInvoices() {
        DemoData data = new DemoData();
        StorageCharge charge=data.batch.closeCharge(day(1),data.billing).orElseThrow();
        Invoice first=new Invoice(id("i1"),data.farmer,data.warehouse);
        Invoice second=new Invoice(id("i2"),data.farmer,data.warehouse);
        InvoiceItem item=first.addStorageCharge(charge);
        assertThrows(InvalidTransactionException.class, () -> second.addStorageCharge(charge));
        first.removeDraftItem(item.getId());
        assertNotNull(second.addStorageCharge(charge));
    }
    @Test void foreignOwnerAndUnrecordedChargesAreRejected() {
        DemoData data = new DemoData();
        StorageCharge real=data.batch.closeCharge(day(1),data.billing).orElseThrow();
        assertThrows(InvalidTransactionException.class, () -> new Invoice(id("foreign"),data.trader,data.warehouse).addStorageCharge(real));
        StorageCharge forged=new StorageCharge(data.batch,START,day(1),number("1000"),number("1"));
        assertThrows(InvalidTransactionException.class, () -> new Invoice(id("fake"),data.farmer,data.warehouse).addStorageCharge(forged));
    }
    @Test void failedIssueDoesNotAlterDraftInvoice() {
        DemoData data = new DemoData();
        Invoice invoice=new Invoice(id("i"),data.farmer,data.warehouse);
        invoice.addStorageCharge(data.batch.closeCharge(day(3),data.billing).orElseThrow());
        assertThrows(InvalidTransactionException.class, () -> invoice.issue(data.manager,day(2)));
        assertEquals(InvoiceStatus.DRAFT,invoice.getStatus());
        assertNull(invoice.getIssuedAt());
    }
    @Test void monetaryOverflowDuringReleaseLeavesAllStateUnchanged() {
        DemoData data = new DemoData("1000000000","1000000000","0","1000000");
        assertThrows(IllegalArgumentException.class, () -> data.inventory.release(id("r"),data.withdrawal("overflow","1",day(1)),data.staff,day(1)));
        assertEquals(number("1000000000.000"),data.batch.getRemainingKg());
        assertTrue(data.batch.getCharges().isEmpty());
        assertEquals(1,data.batch.getMovements().size());
    }
    @Test void wrongUnitRateAndFractionalTimestampAreRejected() {
        DemoData data = new DemoData();
        StorageRate foreign = new StorageRate(id("foreign-rate"),id("foreign-unit"),START,BillingPeriod.DAILY,number("1"),BigDecimal.ZERO,BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> data.billing.calculateCharge(data.unit,foreign,number("1"),START,day(1)));
        assertThrows(IllegalArgumentException.class, () -> data.batch.closeCharge(START.plusNanos(1),data.billing));
    }
}

