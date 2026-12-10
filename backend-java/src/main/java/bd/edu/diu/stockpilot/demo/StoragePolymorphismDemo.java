package bd.edu.diu.stockpilot.demo;

import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.service.BillingService;
import java.math.BigDecimal;
import java.util.Set;

public final class StoragePolymorphismDemo {
    private StoragePolymorphismDemo() { }
    public static void main(String[] args) {
        System.out.println("SYNTHETIC configured equipment profiles; NOT verified food-storage guidance");
        StorageUnit[] units = {
            new GeneralStorage(DemoData.id("general"), DemoData.number("2000"), DemoData.conditions("20", "25", false)),
            new ColdStorage(DemoData.id("frozen"), DemoData.number("2000"), DemoData.conditions("-25", "-18", false)),
            new RefrigeratedStorage(DemoData.id("chilled"), DemoData.number("2000"), DemoData.conditions("2", "8", false)),
            new VentilatedStorage(DemoData.id("airflow"), DemoData.number("2000"), DemoData.conditions("15", "25", true))
        };
        ProductCategory category = new ProductCategory(DemoData.id("poly-cat"), "Synthetic comparison");
        Product broad = new Product(DemoData.id("poly-product"), "Synthetic non-airflow item", category,
                DemoData.conditions("-40", "45", false), Set.of(StorageType.GENERAL, StorageType.COLD, StorageType.REFRIGERATED), 30);
        Product airy = new Product(DemoData.id("airy-product"), "Synthetic airflow item", category,
                DemoData.conditions("0", "40", true), Set.of(StorageType.VENTILATED), 30);
        BillingService billing = new BillingService();
        for (StorageUnit unit : units) {
            StorageRate rate = new StorageRate(DemoData.id("rate-" + unit.getId()), unit.getId(), DemoData.START, BillingPeriod.DAILY,
                    DemoData.number("0.50"), DemoData.number("0.20"), DemoData.number("0.10"));
            // Array and runtime polymorphism: no switch duplicates subtype rules.
            System.out.println(unit.getStorageType() + " broad-compatible=" + unit.isCompatible(broad)
                    + ", airflow-compatible=" + unit.isCompatible(airy)
                    + ", 1000kg/day BDT=" + billing.calculateCharge(unit, rate, DemoData.number("1000"), DemoData.day(0), DemoData.day(1)));
            if (unit instanceof ColdStorage) {
                // Safe cast for console inspection only; allocation relies on polymorphism.
                ColdStorage frozen = (ColdStorage) unit;
                System.out.println("Configured frozen maximum C: " + frozen.getConditions().getMaximumCelsius());
            }
        }
    }
}

