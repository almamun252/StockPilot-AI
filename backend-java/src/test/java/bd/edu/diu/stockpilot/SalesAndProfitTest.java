package bd.edu.diu.stockpilot;

import bd.edu.diu.stockpilot.demo.DemoData;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.*;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.service.ProfitAnalysisService;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static bd.edu.diu.stockpilot.demo.DemoData.*;
import static org.junit.jupiter.api.Assertions.*;

class SalesAndProfitTest {
    @Test void standaloneSaleRecordCannotExceedOrPredateItsRelease() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(1)),data.staff,day(1));
        assertThrows(IllegalArgumentException.class, () -> new SalesTransaction(id("bad-record"),release,null,
                SaleOrigin.AFTER_WITHDRAWAL,number("401"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,
                BigDecimal.ZERO,BigDecimal.ZERO,day(2)));
        assertThrows(IllegalArgumentException.class, () -> new SalesTransaction(id("past-record"),release,null,
                SaleOrigin.AFTER_WITHDRAWAL,number("1"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,
                BigDecimal.ZERO,BigDecimal.ZERO,START));
        assertEquals(number("400.000"),release.getUnsoldKg());
    }
    @Test void invalidSaleAmountsDoNotConsumeReleasedCostOrQuantity() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(1)),data.staff,day(1));
        assertThrows(IllegalArgumentException.class, () -> data.inventory.recordSale(id("bad"),release,data.farmer,
                number("100"),number("-1"),BigDecimal.ZERO,BigDecimal.ZERO,day(2)));
        assertEquals(number("400.000"),release.getUnsoldKg());
        assertTrue(release.getSales().isEmpty());
    }
    @Test void laterSaleDoesNotDeductStockAgain() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(3)),data.staff,day(3));
        SalesTransaction sale=data.inventory.recordSale(id("sale"),release,data.farmer,number("400"),number("14000"),number("100"),BigDecimal.ZERO,day(4));
        assertEquals(number("600.000"),data.batch.getRemainingKg());
        assertEquals(2,data.batch.getMovements().size());
        assertEquals(number("0.000"),release.getUnsoldKg());
        assertEquals(number("5300.00"),new ProfitAnalysisService(data.billing).analyze(sale).getNetProfit());
    }
    @Test void cumulativeSaleAllocationCannotExceedPhysicalRelease() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(1)),data.staff,day(1));
        data.inventory.recordSale(id("s1"),release,data.farmer,number("250"),number("1000"),BigDecimal.ZERO,BigDecimal.ZERO,day(2));
        assertThrows(InvalidTransactionException.class, () -> data.inventory.recordSale(id("s2"),release,data.farmer,number("151"),number("1000"),BigDecimal.ZERO,BigDecimal.ZERO,day(2)));
        assertEquals(number("150.000"),release.getUnsoldKg());
        assertEquals(1,release.getSales().size());
    }
    @Test void duplicateSaleIdDoesNotAllocateAgain() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(1)),data.staff,day(1));
        data.inventory.recordSale(id("same-sale"),release,data.farmer,number("100"),number("1000"),BigDecimal.ZERO,BigDecimal.ZERO,day(2));
        assertThrows(InvalidTransactionException.class, () -> data.inventory.recordSale(id("same-sale"),release,data.farmer,number("100"),number("1000"),BigDecimal.ZERO,BigDecimal.ZERO,day(2)));
        assertEquals(number("300.000"),release.getUnsoldKg());
    }
    @Test void foreignSellerAndPredatedSaleAreRejected() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(3)),data.staff,day(3));
        assertThrows(InvalidTransactionException.class, () -> data.inventory.recordSale(id("s"),release,data.trader,number("1"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,day(4)));
        assertThrows(InvalidTransactionException.class, () -> data.inventory.recordSale(id("s"),release,data.farmer,number("1"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,day(2)));
    }
    @Test void directSaleRequiresOwnerIntentAndDeductsOnlyOnce() {
        DemoData data = new DemoData();
        WithdrawalRequest request=data.withdrawal("direct","400",day(3));
        SaleIntent intent=new SaleIntent(id("intent"),request,data.farmer,number("14000"),number("100"),BigDecimal.ZERO,day(3));
        data.inventory.submitSaleIntent(intent);
        assertThrows(InvalidTransactionException.class, () -> data.inventory.release(id("ordinary"),request,data.staff,day(3)));
        StockRelease release=data.inventory.executeDirectSale(id("direct-release"),intent,id("direct-sale"),data.staff,day(3));
        assertTrue(intent.isExecuted());
        assertEquals(SaleOrigin.WAREHOUSE_DIRECT,release.getSales().get(0).getOrigin());
        assertEquals(number("600.000"),data.batch.getRemainingKg());
        assertThrows(InvalidTransactionException.class, () -> data.inventory.executeDirectSale(id("again"),intent,id("again-sale"),data.staff,day(3)));
    }
    @Test void failedDirectSaleDoesNotCreateStockOrBillingEffects() {
        DemoData data = new DemoData();
        WithdrawalRequest request=data.withdrawal("too-large","1001",day(3));
        SaleIntent intent=new SaleIntent(id("intent"),request,data.farmer,number("100"),BigDecimal.ZERO,BigDecimal.ZERO,day(3));
        data.inventory.submitSaleIntent(intent);
        assertThrows(InsufficientStockException.class, () -> data.inventory.executeDirectSale(id("release"),intent,id("sale"),data.staff,day(3)));
        assertFalse(intent.isExecuted());
        assertEquals(WithdrawalStatus.APPROVED,request.getStatus());
        assertTrue(data.batch.getCharges().isEmpty());
    }
    @Test void cancellationAllowsPlainWithdrawalButNeverCancelledDirectSale() {
        DemoData data = new DemoData();
        WithdrawalRequest request=data.withdrawal("cancel","100",day(1));
        SaleIntent intent=new SaleIntent(id("intent"),request,data.farmer,number("100"),BigDecimal.ZERO,BigDecimal.ZERO,day(1));
        data.inventory.submitSaleIntent(intent);
        intent.cancel(data.farmer);
        assertThrows(InvalidTransactionException.class, () -> data.inventory.executeDirectSale(id("bad"),intent,id("bad-sale"),data.staff,day(1)));
        assertNotNull(data.inventory.release(id("good"),request,data.staff,day(1)));
    }
    @Test void costResidualsAreConservedAcrossReleasesAndSplitSales() {
        DemoData data = new DemoData("1","2","0.01","0.01");
        StockRelease a=data.inventory.release(id("a"),data.withdrawal("a","0.333",day(1)),data.staff,day(1));
        StockRelease b=data.inventory.release(id("b"),data.withdrawal("b","0.333",day(1)),data.staff,day(1));
        StockRelease c=data.inventory.release(id("c"),data.withdrawal("c","0.334",day(1)),data.staff,day(1));
        assertEquals(number("0.01"),a.getInitialCost().add(b.getInitialCost()).add(c.getInitialCost()));
        assertEquals(number("0.01"),a.getStorageCost().add(b.getStorageCost()).add(c.getStorageCost()));
        SalesTransaction one=data.inventory.recordSale(id("s1"),c,data.farmer,number("0.100"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,day(1));
        SalesTransaction two=data.inventory.recordSale(id("s2"),c,data.farmer,number("0.234"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,day(1));
        assertEquals(c.getInitialCost(),one.getInitialCost().add(two.getInitialCost()));
        assertEquals(c.getStorageCost(),one.getStorageCost().add(two.getStorageCost()));
    }
    @Test void profitMayBeNegativeAndNeverUsesWarehouseReceiptsAsRevenue() {
        DemoData data = new DemoData();
        StockRelease release=data.inventory.release(id("r"),data.withdrawal("w","400",day(3)),data.staff,day(3));
        SalesTransaction sale=data.inventory.recordSale(id("loss"),release,data.farmer,number("400"),number("1"),BigDecimal.ZERO,BigDecimal.ZERO,day(3));
        ProfitAnalysis result=new ProfitAnalysisService(data.billing).analyze(sale);
        assertEquals(number("-8599.00"),result.getNetProfit());
        assertEquals(number("1.00"),result.getRevenue());
    }
    @Test void forecastDependencyIsASeparatedSyntheticScenario() {
        DemoData data = new DemoData();
        PriceForecast forecast=new PriceForecast(data.product.getId(),"synthetic",LocalDate.of(2026,12,3),LocalDate.of(2026,12,6),number("35"),DataProvenance.SIMULATED,"TEST-SCENARIO");
        ProfitAnalysisService service=new ProfitAnalysisService(data.billing);
        ProfitAnalysis noTransport=service.analyze(data.batch,forecast);
        ProfitAnalysis withTransport=service.analyze(data.batch,forecast,number("100"));
        assertEquals(number("100.00"),noTransport.getNetProfit().subtract(withTransport.getNetProfit()));
        assertTrue(noTransport.getAssumptions().contains("Zero transport"));
        assertEquals(number("1000.000"),data.batch.getRemainingKg());
        assertTrue(data.batch.getCharges().isEmpty());
    }
}

