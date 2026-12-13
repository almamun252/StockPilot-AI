package bd.edu.diu.stockpilot.infrastructure.demo;

import bd.edu.diu.stockpilot.api.dto.MarketRequests.*;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.market.MarketApplicationService;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Synthetic inputs are replayed through actual application/domain services in one rollback-capable
 * transaction.
 */
public final class DemoDataInitializer {
  public static final String PASSWORD =
      "Demo@123"; // Explicitly public, isolated university-demo credential only.
  public static final List<String> EMAILS =
      List.of(
          "admin@stockpilot.demo",
          "manager@stockpilot.demo",
          "staff@stockpilot.demo",
          "farmer@stockpilot.demo",
          "trader@stockpilot.demo",
          "market@stockpilot.demo");
  private final DemoEnvironment demo;
  private final ConfigurableApplicationContext context;
  private JdbcTemplate jdbc;
  private DemoClock clock;
  private LocalDate day;
  private Instant now;
  private AccountService accounts;
  private CatalogService catalog;
  private IntakeService intake;
  private BillingApplicationService billing;
  private WithdrawalSalesService sales;
  private QualityMonitoringService quality;
  private MarketApplicationService market;

  public DemoDataInitializer(DemoEnvironment demo, ConfigurableApplicationContext context) {
    this.demo = demo;
    this.context = context;
  }

  public void initialize() {
    if (!demo.enabled()) {
      return;
    }
    jdbc = context.getBean(JdbcTemplate.class);
    clock = (DemoClock) context.getBean(Clock.class);
    now = clock.instant();
    day = now.atZone(ZoneId.of("Asia/Dhaka")).toLocalDate();
    context
        .getBean(TransactionTemplate.class)
        .executeWithoutResult(
            transaction -> {
              jdbc.execute(
                  "CREATE TABLE IF NOT EXISTS demo_seed(id INTEGER PRIMARY KEY CHECK(id=1),version"
                      + " INTEGER NOT NULL,initialized_on TEXT NOT NULL) STRICT");
              if (jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed", Integer.class) > 0) {
                polishDisplayNames();
                return;
              }
              if (jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class) > 0) {
                throw new IllegalStateException(
                    "Refusing to adopt populated database without demo initialization marker");
              }
              accounts = context.getBean(AccountService.class);
              catalog = context.getBean(CatalogService.class);
              intake = context.getBean(IntakeService.class);
              billing = context.getBean(BillingApplicationService.class);
              sales = context.getBean(WithdrawalSalesService.class);
              quality = context.getBean(QualityMonitoringService.class);
              market = context.getBean(MarketApplicationService.class);
              int version=jdbc.queryForObject("SELECT MAX(version) FROM schema_migrations",Integer.class);
              if(version<12&&context.getEnvironment().matchesProfiles("test"))seed();else seedMinimal();
              jdbc.update("INSERT INTO demo_seed VALUES(1,1,?)", day.toString());
              polishDisplayNames();
            });
  }

  private void polishDisplayNames() {
    new DemoDisplayNames(
            jdbc,
            jdbc.queryForObject("SELECT initialized_on FROM demo_seed WHERE id=1", String.class))
        .apply();
  }

  private String key() {
    return UUID.randomUUID().toString();
  }

  private BigDecimal number(String value) {
    return new BigDecimal(value);
  }

  private Instant at(int days) {
    return day.plusDays(days).atTime(12, 0).atZone(ZoneId.of("Asia/Dhaka")).toInstant();
  }

  private String customer(String email, String name, Role role) {
    var user =
        accounts.register(
            email,
            PASSWORD,
            name,
            role,
            "SYNTHETIC DEMO",
            "Fictional Bangladesh profile; university demo only");
    accounts.changeStatus(
        admin, user.getId(), AccountStatus.ACTIVE, "Synthetic demo activation", key());
    return user.getId();
  }

  private String admin;

  private void seedMinimal(){
    admin=accounts.bootstrapAdministrator(EMAILS.get(0),PASSWORD,"Nadia Rahman").getId();
    accounts.createPrivileged(admin,EMAILS.get(1),PASSWORD,DemoDisplayNames.MANAGERS.get(0),Role.WAREHOUSE_MANAGER);
    accounts.createPrivileged(admin,EMAILS.get(2),PASSWORD,DemoDisplayNames.STAFF.get(0),Role.WAREHOUSE_STAFF);
    customer(EMAILS.get(3),DemoDisplayNames.FARMERS.get(0),Role.FARMER);customer(EMAILS.get(4),DemoDisplayNames.TRADERS.get(0),Role.TRADER);
    for(String city:List.of("Dhaka","Tangail","Bogura","Rangpur","Rajshahi","Dinajpur","Chattogram","Mymensingh")){Location location=new Location();location.setName(city+" Bazaar");location.setDistrict(city);location.setLocation("Synthetic demonstration location");market.createLocation(admin,location,key());}
    jdbc.update("INSERT INTO demo_seed_policy VALUES(1,'CATALOG_ONLY_V6')");
  }

  private void seed() {
    List<String> managers = new ArrayList<>(),
        staff = new ArrayList<>(),
        owners = new ArrayList<>(),
        products = new ArrayList<>(),
        warehouses = new ArrayList<>(),
        units = new ArrayList<>();
    try (var replay = clock.at(at(-30))) {
      admin = accounts.bootstrapAdministrator(EMAILS.get(0), PASSWORD, "Nadia Rahman").getId();
      for (int i = 0; i < 2; i++) {
        managers.add(
            accounts
                .createPrivileged(
                    admin,
                    i == 0 ? EMAILS.get(1) : "manager2@stockpilot.demo",
                    PASSWORD,
                    DemoDisplayNames.MANAGERS.get(i),
                    Role.WAREHOUSE_MANAGER)
                .getId());
      }
      for (int i = 0; i < 3; i++) {
        staff.add(
            accounts
                .createPrivileged(
                    admin,
                    i == 0 ? EMAILS.get(2) : "staff" + (i + 1) + "@stockpilot.demo",
                    PASSWORD,
                    DemoDisplayNames.STAFF.get(i),
                    Role.WAREHOUSE_STAFF)
                .getId());
      }
      for (int i = 0; i < 10; i++) {
        owners.add(
            customer(
                i == 0 ? EMAILS.get(3) : "farmer" + (i + 1) + "@stockpilot.demo",
                DemoDisplayNames.FARMERS.get(i),
                Role.FARMER));
      }
      for (int i = 0; i < 5; i++) {
        owners.add(
            customer(
                i == 0 ? EMAILS.get(4) : "trader" + (i + 1) + "@stockpilot.demo",
                DemoDisplayNames.TRADERS.get(i),
                Role.TRADER));
      }
      List<String> categories = new ArrayList<>();
      for (String name : List.of("Cereals", "Vegetables", "Pulses", "Fruit", "Spices")) {
        categories.add(
            catalog
                .saveCategory(admin, null, name, "Synthetic university dataset", true, key())
                .getDomain()
                .getId());
      }
      String[] crops = {
        "Rice",
        "Potato",
        "Onion",
        "Garlic",
        "Wheat",
        "Maize",
        "Lentils",
        "Tomato",
        "Mango",
        "Ginger",
        "Turmeric",
        "Chilli",
        "Cabbage",
        "Eggplant",
        "Chickpea"
      };
      for (int i = 0; i < crops.length; i++) {
        products.add(
            catalog
                .saveProduct(
                    admin,
                    null,
                    crops[i],
                    categories.get(i % 5),
                    "SYNTHETIC: illustrative conditions, not agricultural safety guidance",
                    "KG",
                    120,
                    BigDecimal.ZERO,
                    number("30"),
                    false,
                    Set.of(StorageType.GENERAL, StorageType.REFRIGERATED),
                    true,
                    key())
                .getDomain()
                .getId());
      }
      String[] regions = {"Tangail", "Bogura", "Rangpur"};
      for (int w = 0; w < 3; w++) {
        String warehouse =
            catalog
                .saveWarehouse(
                    admin,
                    null,
                    managers.get(w % 2),
                    regions[w] + " Harvest Hub",
                    regions[w],
                    "SYNTHETIC university warehouse",
                    true,
                    key())
                .getDomain()
                .getId();
        warehouses.add(warehouse);
        catalog.assignUser(admin, warehouse, staff.get(w), true, key());
        for (int u = 0; u < 4; u++) {
          StorageType type =
              u == 2
                  ? StorageType.REFRIGERATED
                  : u == 3 ? StorageType.VENTILATED : StorageType.GENERAL;
          String unit =
              catalog
                  .saveUnit(
                      admin,
                      null,
                      "DEMO-" + (w + 1) + "-" + (u + 1),
                      type,
                      number("20000"),
                      warehouse,
                      BigDecimal.ZERO,
                      u == 2 ? number("10") : number("30"),
                      u == 3,
                      true,
                      key())
                  .getDomain()
                  .getId();
          units.add(unit);
          catalog.addRate(
              managers.get(w % 2),
              unit,
              at(-29),
              BillingPeriod.DAILY,
              number("0.02"),
              u == 2 ? number("0.01") : BigDecimal.ZERO,
              u == 3 ? number("0.005") : BigDecimal.ZERO,
              key());
        }
      }
    }
    List<String> batches = new ArrayList<>(), batchOwners = new ArrayList<>();
    try (var replay = clock.at(at(-20))) {
      for (int i = 0; i < 40; i++) {
        int ownerIndex = i < 8 ? (i % 2 == 0 ? 0 : 10) : (i % 15);
        String owner = owners.get(ownerIndex);
        int w = i % 3;
        String request =
            intake
                .submit(
                    owner,
                    products.get(i % 15),
                    warehouses.get(w),
                    number("1000"),
                    day.minusDays(22),
                    ownerIndex < 10,
                    ownerIndex < 10 ? null : "SYNTHETIC-LOT-" + i,
                    null,
                    null,
                    30,
                    "Synthetic demonstration request " + (i + 1),
                    key())
                .getId();
        if (i >= 35) {
          if (i == 39) {
            intake.cancel(owner, request, "Synthetic cancelled request", key());
          }
          continue;
        }
        intake.inspect(
            staff.get(w),
            request,
            number("1000"),
            ProductCondition.GOOD,
            true,
            number("8"),
            "Synthetic intake inspection",
            key());
        intake.decision(managers.get(w % 2), request, i != 34, "Synthetic decision", key());
        if (i >= 30) {
          continue;
        }
        // Receiving evidence is recorded after approval, as the real intake workflow requires.
        intake.inspect(
            staff.get(w),
            request,
            number("1000"),
            ProductCondition.GOOD,
            true,
            number("8"),
            "Synthetic receiving confirmation",
            key());
        String batch =
            intake
                .completeDeposit(
                    staff.get(w),
                    request,
                    units.get(w * 4 + i % 2),
                    number("1000"),
                    number(String.valueOf(10000 + (i % 15) * 1000)),
                    day.plusDays(90),
                    key())
                .getId();
        batches.add(batch);
        batchOwners.add(owner);
        quality.inspect(
            staff.get(w),
            batch,
            ProductCondition.GOOD,
            number("8"),
            120,
            BigDecimal.ZERO,
            day.plusDays(60),
            "Synthetic original quality inspection",
            key());
      }
    }
    bill(managers, warehouses, -10);
    try (var replay = clock.at(at(-5))) {
      for (int i = 0; i < 20; i++) {
        int w = i % 3;
        String owner = batchOwners.get(i), batch = batches.get(i);
        BigDecimal quantity = i < 15 ? number("100") : number("1000");
        String request = sales.request(owner, batch, quantity, key()).get("id").toString();
        sales.decide(managers.get(w % 2), request, "APPROVE", null, key());
        String release =
            sales
                .release(
                    staff.get(w),
                    request,
                    quantity,
                    "\"" + intake.batch(owner, batch).getVersion() + "\"",
                    key(),
                    false)
                .get("id")
                .toString();
        int saleCount = i < 10 ? 2 : 1;
        BigDecimal sold = quantity.divide(number("2"));
        for (int j = 0; j < saleCount; j++) {
          sales.sell(
              owner,
              release,
              sold,
              sold.multiply(number(String.valueOf(40 + i % 15 * 5))),
              number("5"),
              BigDecimal.ZERO,
              at(-5),
              "Synthetic buyer; no real transaction",
              key());
        }
      }
    }
    bill(managers, warehouses, -1);
    try (var replay = clock.at(now)) {
      int inspected = 0;
      for (int i = 0; i < 30 && inspected < 20; i++) {
        if (i >= 15 && i < 20) {
          continue;
        }
        quality.inspect(
            staff.get(i % 3),
            batches.get(i),
            i == 6 ? ProductCondition.AT_RISK : ProductCondition.GOOD,
            number("8"),
            i == 6 ? 3 : 90,
            BigDecimal.ZERO,
            i == 6 ? day : day.plusDays(50),
            "Synthetic current quality observation",
            key());
        inspected++;
      }
      // Keep representative owner withdrawals waiting for action, with no inventory deduction.
      sales.request(batchOwners.get(0), batches.get(0), number("50"), key());
      String approved =
          sales
              .request(batchOwners.get(1), batches.get(1), number("50"), key())
              .get("id")
              .toString();
      sales.decide(managers.get(1), approved, "APPROVE", null, key());
      seedMarkets(products);
      seedOwnedStorage(managers.get(0), owners, products, warehouses.get(0), units.get(0));
    }
  }

  private void bill(List<String> managers, List<String> warehouses, int days) {
    try (var replay = clock.at(at(days))) {
      int index = 0;
      for (int w = 0; w < 3; w++) {
        for (var invoice :
            billing.generate(managers.get(w % 2), warehouses.get(w), at(days), key())) {
          if (index % 3 != 0) {
            BigDecimal total = new BigDecimal(invoice.get("totalBdt").toString());
            billing.pay(
                managers.get(w % 2),
                invoice.get("id").toString(),
                index % 3 == 1 ? total.divide(number("2"), 2, RoundingMode.HALF_UP) : total,
                "DEMO-RECEIPT-" + days + "-" + index,
                key());
          }
          index++;
        }
      }
    }
  }

  private void seedOwnedStorage(
      String manager, List<String> owners, List<String> products, String warehouse, String unit) {
    if (jdbc.queryForObject(
            "SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='warehouse_ownership'",
            Integer.class)
        == 0) return; // Historical V009 test fixtures remain valid.
    var inventory =
        context.getBean(bd.edu.diu.stockpilot.application.owned.OwnedInventoryService.class);
    var business =
        context.getBean(bd.edu.diu.stockpilot.application.owned.WarehouseBusinessService.class);
    business.grant(admin, warehouse, Map.of("ownerId", manager), key());
    for (int index = 0; index < 2; index++) {
      String owner = owners.get(index == 0 ? 0 : 10);
      var location =
          inventory.saveLocation(
              owner,
              null,
              Map.of(
                  "name",
                  index == 0 ? "Farm Home Storeroom" : "Trader Storeroom",
                  "storageType",
                  index == 0 ? "HOME" : "STOREROOM",
                  "environment",
                  "DRY",
                  "capacityKg",
                  "1000",
                  "ventilation",
                  "UNKNOWN",
                  "dailyExpenseBdt",
                  "2.00",
                  "active",
                  true),
              key());
      var data = new LinkedHashMap<String, Object>();
      data.put("productId", products.get(index));
      data.put("locationId", location.get("id"));
      data.put("origin", index == 0 ? "OWN_HARVEST" : "PURCHASED");
      data.put("originOn", day.minusDays(4).toString());
      data.put("storedOn", day.minusDays(3).toString());
      data.put("quantityKg", "100");
      data.put("acquisitionBdt", "1000.01");
      data.put("transportBdt", "20");
      data.put("handlingBdt", "10");
      data.put("costsComplete", true);
      data.put("condition", "NORMAL");
      data.put("variety", "Unknown synthetic variety");
      var stock = inventory.register(owner, data, key());
      String stockId = stock.get("id").toString();
      inventory.condition(
          owner,
          stockId,
          Map.of(
              "condition",
              "NORMAL",
              "notes",
              "Synthetic observation; not food-safety evidence",
              "reviewOn",
              day.plusDays(2).toString()),
          key());
      inventory.sell(
          owner,
          stockId,
          Map.of(
              "quantityKg",
              "10",
              "priceBdtPerKg",
              "20",
              "transportBdt",
              "0",
              "handlingBdt",
              "0",
              "otherBdt",
              "0",
              "soldOn",
              day.toString(),
              "buyer",
              "Synthetic buyer"),
          key());
    }
    String secondMarket =
        jdbc.queryForObject(
            "SELECT id FROM market_locations WHERE name LIKE 'tangail%'", String.class);
    for (int index = 0; index < 30; index++) {
      Observation observation = new Observation();
      observation.setProductId(products.get(0));
      observation.setMarketId(secondMarket);
      observation.setObservedOn(day.minusDays(29 - index));
      observation.setPriceBdt(number("68").add(number("0.05").multiply(BigDecimal.valueOf(index))));
      observation.setUnit("KG");
      observation.setPriceType("WHOLESALE");
      observation.setProvenance(DataProvenance.SIMULATED);
      observation.setSource("SYNTHETIC V3 MARKET COMPARISON");
      observation.setSourceReference("Invented university scenario, never a real quote");
      observation.setVerified(false);
      market.create(admin, observation, key());
    }
    var owned =
        bd.edu.diu.stockpilot.application.owned.OwnedValues.fields(
            "productId",
            products.get(0),
            "unitId",
            unit,
            "origin",
            "PURCHASED",
            "originOn",
            day.minusDays(2).toString(),
            "storedOn",
            day.minusDays(1).toString(),
            "quantityKg",
            "100",
            "acquisitionBdt",
            "5000",
            "transportBdt",
            "0",
            "handlingBdt",
            "0",
            "costsComplete",
            true,
            "condition",
            "NORMAL");
    inventory.register(manager, owned, key());
    business.expense(
        manager,
        warehouse,
        Map.of(
            "category",
            "ELECTRICITY",
            "amountBdt",
            "250",
            "spentOn",
            day.toString(),
            "description",
            "Synthetic recorded paid operating expense"),
        key());
  }

  private void seedMarkets(List<String> products) {
    String[] cities = {
      "Dhaka", "Tangail", "Bogura", "Rangpur", "Rajshahi", "Dinajpur", "Chattogram", "Mymensingh"
    };
    int[] bases = {50, 35, 60, 110, 42, 30, 95, 55};
    for (int m = 0; m < 8; m++) {
      Location location = new Location();
      location.setName(cities[m] + " Bazaar");
      location.setLocation("Synthetic demonstration location");
      location.setDistrict(cities[m]);
      String id = market.createLocation(admin, location, key()).get("id").toString();
      for (int i = 0; i < 180; i++) {
        BigDecimal price = number(String.valueOf(bases[m]));
        if (m % 4 == 0) {
          price = price.add(number("0.12").multiply(BigDecimal.valueOf(i)));
        } else if (m % 4 == 1) {
          price = price.add(number("0.10").multiply(BigDecimal.valueOf(179 - i)));
        } else if (m % 4 == 3) {
          price = price.add(BigDecimal.valueOf((i % 9) - 4).multiply(number("0.15")));
        }
        Observation observation = new Observation();
        observation.setProductId(products.get(m));
        observation.setMarketId(id);
        observation.setObservedOn(day.minusDays(179 - i));
        observation.setPriceBdt(price);
        observation.setUnit("KG");
        observation.setPriceType("WHOLESALE");
        observation.setProvenance(DataProvenance.SIMULATED);
        observation.setSource("SYNTHETIC UNIVERSITY DEMO");
        observation.setSourceReference("Reproducible invented prices; not actual observations");
        observation.setVerified(false);
        market.create(admin, observation, key());
      }
      for (String algorithm :
          List.of("SIMPLE_MOVING_AVERAGE", "WEIGHTED_MOVING_AVERAGE", "LINEAR_REGRESSION")) {
        for (int horizon : List.of(7, 14, 30)) {
          Forecast forecast = new Forecast();
          forecast.setProductId(products.get(m));
          forecast.setMarketId(id);
          forecast.setPriceType("WHOLESALE");
          forecast.setProvenance(DataProvenance.SIMULATED);
          forecast.setCutoff(day);
          forecast.setHorizonDays(horizon);
          forecast.setWindowDays(30);
          forecast.setMaximumRatio(number("4"));
          forecast.setAlgorithm(algorithm);
          market.generate(admin, forecast, key());
        }
      }
    }
  }

  public Map<String, Object> status() {
    if (!demo.enabled()) {
      return Map.of("enabled", false);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("enabled", true);
    out.put("synthetic", true);
    out.put("password", PASSWORD);
    out.put("emails", EMAILS);
    out.put("marketRole", jdbc.queryForObject("SELECT COALESCE((SELECT role FROM users WHERE email='market@stockpilot.demo'),'MARKET_REPRESENTATIVE')", String.class));
    String initialized =
        jdbc.queryForObject("SELECT initialized_on FROM demo_seed WHERE id=1", String.class);
    out.put("initializedOn", initialized);
    out.put("stale", !LocalDate.parse(initialized).equals(LocalDate.now(ZoneId.of("Asia/Dhaka"))));
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (String table :
        List.of(
            "users",
            "warehouses",
            "storage_units",
            "product_categories",
            "products",
            "storage_requests",
            "storage_batches",
            "market_locations",
            "market_observations",
            "quality_inspections",
            "invoices",
            "invoice_payments",
            "stock_releases",
            "sales_transactions",
            "notifications")) {
      counts.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class));
    }
    out.put("counts", counts);
    out.put(
        "scenarios",
        jdbc.queryForList(
            "SELECT b.id AS batchId,u.email AS ownerEmail,r.product_id AS productId,f.market_id AS"
                + " marketId,f.id AS forecastId FROM storage_batches b JOIN stock_deposits d ON"
                + " d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id JOIN users u ON"
                + " u.id=r.owner_id JOIN products p ON p.id=r.product_id JOIN market_forecasts f ON"
                + " f.product_id=r.product_id WHERE b.remaining_grams>0 AND"
                + " f.provenance='SIMULATED' AND f.algorithm='LINEAR_REGRESSION' AND"
                + " f.horizon_days=7 ORDER BY CASE WHEN p.name LIKE 'Rice%' THEN 0 WHEN p.name LIKE"
                + " 'Potato%' THEN 1 ELSE 2 END,b.id"));
    return out;
  }
}
