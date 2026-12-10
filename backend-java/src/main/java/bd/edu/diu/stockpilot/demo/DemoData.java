package bd.edu.diu.stockpilot.demo;

import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.service.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** Explicitly SYNTHETIC classroom fixtures, never agricultural storage guidance. */
public final class DemoData {
    public static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
    public static final String PRODUCT_ID = "00000000-0000-0000-0000-000000000101";
    public final Farmer farmer;
    public final Trader trader;
    public final WarehouseStaff staff;
    public final WarehouseManager manager;
    public final Warehouse warehouse;
    public final GeneralStorage unit;
    public final Product product;
    public final BillingService billing = new BillingService();
    public final InventoryService inventory = new InventoryService(billing);
    public final StorageBatch batch;

    public DemoData() { this("1000", "2000", "20000.00", "0.50"); }
    public DemoData(String quantity, String capacity, String initialCost, String dailyRate) {
        farmer = new Farmer(id("farmer"), "farmer@example.invalid", "Synthetic Farmer", AccountStatus.ACTIVE, "TEST", "Synthetic Bangladesh");
        trader = new Trader(id("trader"), "trader@example.invalid", "Synthetic Trader", AccountStatus.ACTIVE, "TEST", "Synthetic Bangladesh");
        staff = new WarehouseStaff(id("staff"), "staff@example.invalid", "Synthetic Staff", AccountStatus.ACTIVE);
        manager = new WarehouseManager(id("manager"), "manager@example.invalid", "Synthetic Manager", AccountStatus.ACTIVE);
        warehouse = new Warehouse(id("warehouse"), manager.getId(), "Synthetic warehouse", "Synthetic Dhaka");
        warehouse.assignStaff(staff);
        warehouse.assignStaff(manager);
        // These configurable values describe only this synthetic example.
        unit = new GeneralStorage(id("unit"), number(capacity), conditions("20", "25", false));
        warehouse.attachUnit(unit);
        product = new Product(PRODUCT_ID, "Synthetic product", new ProductCategory(id("category"), "Synthetic category"),
                conditions("0", "40", false), Set.of(StorageType.GENERAL), 30);
        unit.registerRate(new StorageRate(id("rate"), unit.getId(), START, BillingPeriod.DAILY,
                number(dailyRate), BigDecimal.ZERO, BigDecimal.ZERO));
        StorageRequest request = request("first", farmer, product, quantity, START);
        StockDeposit deposit = new StockDeposit(id("deposit"), request, number(quantity), number(initialCost), staff, START);
        batch = inventory.deposit(id("batch"), deposit, unit, LocalDate.of(2026, 12, 31));
    }

    public StorageRequest request(String label, Customer owner, Product product, String quantity, Instant at) {
        StorageRequest request = new StorageRequest(id("request-" + label), owner, product, warehouse, number(quantity), at,
                at.atZone(ZoneId.of("Asia/Dhaka")).toLocalDate().minusDays(1), true, "SYNTHETIC-LOT");
        request.inspect(staff, ProductCondition.GOOD, true, at, "Synthetic intake inspection");
        request.approve(manager, at);
        return request;
    }
    public WithdrawalRequest withdrawal(String label, String quantity, Instant at) {
        WithdrawalRequest request = new WithdrawalRequest(id("withdrawal-" + label), batch, farmer, number(quantity), at);
        request.approve(manager, at);
        return request;
    }
    public static BigDecimal number(String text) { return new BigDecimal(text); }
    public static String id(String label) { return UUID.nameUUIDFromBytes(label.getBytes(StandardCharsets.UTF_8)).toString(); }
    public static Instant day(int elapsedDays) { return START.plusSeconds(elapsedDays * 86400L); }
    public static StorageConditions conditions(String minimum, String maximum, boolean airflow) {
        return new StorageConditions(number(minimum), number(maximum), airflow);
    }
}

