package bd.edu.diu.stockpilot.demo;

import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import java.math.BigDecimal;

public final class BillingConsoleDemo {
    private BillingConsoleDemo() { }
    public static void main(String[] args) {
        System.out.println("SYNTHETIC BillingConsoleDemo");
        DemoData data = new DemoData();
        StockRelease first = data.inventory.release(DemoData.id("first-release"), data.withdrawal("first", "400", DemoData.day(3)), data.staff, DemoData.day(3));
        data.inventory.release(DemoData.id("final-release"), data.withdrawal("final", "600", DemoData.day(5)), data.staff, DemoData.day(5));
        Invoice invoice = new Invoice(DemoData.id("invoice"), data.farmer, data.warehouse);
        for (StorageCharge charge : data.batch.getCharges()) { invoice.addStorageCharge(charge); }
        invoice.issue(data.manager, DemoData.day(5));
        invoice.recordPayment(DemoData.id("payment"), DemoData.number("1000"), "SYNTHETIC-RECEIPT", data.manager, DemoData.day(5));
        System.out.println("Invoice BDT=" + invoice.total() + ", paid=" + invoice.paid() + ", outstanding=" + invoice.outstanding());
        System.out.println("Composition item owner invoice: " + invoice.getItems().get(0).getInvoiceId());
        System.out.println("First release allocated storage BDT: " + first.getStorageCost());
        System.out.println("Final quantity kg=" + data.batch.getRemainingKg() + ", later storage estimate BDT=" + data.billing.estimate(data.batch, DemoData.day(8)));
        System.out.println("Overload with explicit handling BDT=" + data.billing.estimate(data.batch, DemoData.day(8), new BigDecimal("5.00")));
        StorageUnit detached = data.warehouse.detachEmptyUnit(data.unit.getId());
        System.out.println("Aggregation: detached unit still exists, ID=" + detached.getId() + ", available=" + detached.getAvailableCapacityKg());
    }
}

