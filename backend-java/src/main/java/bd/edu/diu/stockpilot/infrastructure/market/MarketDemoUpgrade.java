package bd.edu.diu.stockpilot.infrastructure.market;

import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment;
import bd.edu.diu.stockpilot.repository.MarketReportingRepository;
import bd.edu.diu.stockpilot.service.market.MarketDemoGenerator;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Additive, transactional upgrade; synthetic rows never overwrite existing daily observations. */
public final class MarketDemoUpgrade {
  private final DemoEnvironment demo;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final JsonMapper json;
  private final AccountService accounts;
  private final CatalogService catalog;
  private final MarketReportingRepository reporting;

  public MarketDemoUpgrade(
      DemoEnvironment demo,
      JdbcTemplate jdbc,
      TransactionTemplate tx,
      JsonMapper json,
      AccountService accounts,
      CatalogService catalog,
      MarketReportingRepository reporting) {
    this.demo = demo;
    this.jdbc = jdbc;
    this.tx = tx;
    this.json = json;
    this.accounts = accounts;
    this.catalog = catalog;
    this.reporting = reporting;
  }

  private String key(String value) {
    return MarketDemoGenerator.id(value);
  }

  @SuppressWarnings("unchecked")
  public void initialize() {
    if (!demo.enabled()) return;
    // Legacy test fixtures explicitly target earlier schemas; normal applications always target 11.
    if (jdbc.queryForObject(
            "SELECT COUNT(*) FROM sqlite_master WHERE name='market_seed_versions'", Integer.class)
        == 0) return;
    tx.executeWithoutResult(
        status -> {
          if (jdbc.queryForObject(
                  "SELECT COUNT(*) FROM market_seed_versions WHERE version=5", Integer.class)
              > 0) return;
          if (jdbc.queryForObject(
                  "SELECT COUNT(*) FROM demo_seed WHERE id=1 AND version=1", Integer.class)
              != 1) throw new IllegalStateException("Recognized demo marker required");
          String
              admin =
                  jdbc.queryForObject(
                      "SELECT id FROM users WHERE email='admin@stockpilot.demo' AND"
                          + " role='SYSTEM_ADMIN'",
                      String.class),
              at = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
          LocalDate end = LocalDate.now(ZoneId.of("Asia/Dhaka")), start = end.minusDays(179);
          Map<String, Object> data;
          try (var input = new ClassPathResource("market-v5-catalog.json").getInputStream()) {
            data = json.readValue(input, Map.class);
          } catch (Exception error) {
            throw new IllegalStateException("Cannot load demo catalog", error);
          }
          Map<String, String> categories = new LinkedHashMap<>();
          for (var row : (List<Map<String, Object>>) data.get("categories")) {
            String name = row.get("nameEn").toString();
            var old =
                jdbc.queryForList(
                    "SELECT id,description FROM product_categories WHERE"
                        + " lower(trim(name))=lower(?)",
                    name);
            String id =
                old.isEmpty()
                    ? catalog
                        .saveCategory(
                            admin,
                            null,
                            name,
                            "Synthetic university dataset",
                            true,
                            key("category:" + name))
                        .getDomain()
                        .getId()
                    : old.get(0).get("id").toString();
            categories.put(name, id);
            if (old.isEmpty()
                || Objects.toString(old.get(0).get("description"))
                    .toLowerCase(Locale.ROOT)
                    .contains("synthetic")) reporting.localize("product-categories", id, row);
          }
          List<Map<String, Object>> products = new ArrayList<>();
          for (var row : (List<Map<String, Object>>) data.get("products")) {
            String name = row.get("nameEn").toString(), group = row.get("category").toString();
            var old =
                jdbc.queryForList(
                    "SELECT id,description FROM products WHERE lower(trim(name))=lower(?)", name);
            boolean fresh = Set.of("Vegetables", "Fruit", "Roots and tubers").contains(group);
            String id =
                old.isEmpty()
                    ? catalog
                        .saveProduct(
                            admin,
                            null,
                            name,
                            categories.get(group),
                            "SYNTHETIC illustrative configuration; not agricultural safety"
                                + " guidance",
                            "KG",
                            fresh ? 14 : 180,
                            new BigDecimal(fresh ? "0" : "10"),
                            new BigDecimal(fresh ? "15" : "30"),
                            !fresh,
                            fresh
                                ? Set.of(StorageType.REFRIGERATED)
                                : Set.of(StorageType.GENERAL, StorageType.VENTILATED),
                            true,
                            key("product:" + name))
                        .getDomain()
                        .getId()
                    : old.get(0).get("id").toString();
            if (old.isEmpty()
                || Objects.toString(old.get(0).get("description"))
                    .toLowerCase(Locale.ROOT)
                    .contains("synthetic")) reporting.localize("products", id, row);
            var copy = new LinkedHashMap<>(row);
            copy.put("id", id);
            products.add(copy);
            jdbc.update(
                "INSERT OR IGNORE INTO market_seed_members VALUES('products',?,?)", id, name);
          }
          List<String> markets = new ArrayList<>();
          Map<String, String> regions = new HashMap<>();
          for (var row : (List<Map<String, Object>>) data.get("markets")) {
            String name = row.get("nameEn").toString();
            regions.put(
                row.get("regionEn").toString().toLowerCase(Locale.ROOT),
                row.get("regionBn").toString());
            var old =
                jdbc.queryForList(
                    "SELECT id FROM market_locations WHERE lower(trim(name))=lower(?)", name);
            String id = old.isEmpty() ? key("market:" + name) : old.get(0).get("id").toString();
            if (old.isEmpty()) {
              jdbc.update(
                  "INSERT INTO market_locations VALUES(?,?,?,?,?,?)",
                  id,
                  name,
                  "Public market name; no participation implied",
                  row.get("regionEn"),
                  admin,
                  at);
              reporting.localize("markets", id, row);
            }
            markets.add(id);
            jdbc.update(
                "INSERT OR IGNORE INTO market_seed_members VALUES('markets',?,?)", id, name);
          }
          for (var old :
              jdbc.queryForList(
                  "SELECT * FROM market_locations WHERE lower(location)='synthetic demonstration"
                      + " location'")) {
            String id = old.get("id").toString();
            if (!markets.contains(id)) markets.add(id);
            Map<String, Object> names = new LinkedHashMap<>();
            names.put("nameEn", old.get("name"));
            names.put(
                "nameBn",
                regions.get(old.get("district").toString().toLowerCase(Locale.ROOT)) + " বাজার");
            names.put("regionEn", old.get("district"));
            names.put(
                "regionBn", regions.get(old.get("district").toString().toLowerCase(Locale.ROOT)));
            reporting.localize("markets", id, names);
            jdbc.update(
                "INSERT OR IGNORE INTO market_seed_members VALUES('markets',?,?)",
                id,
                "legacy:" + id);
          }
          var old =
              jdbc.queryForList("SELECT id,role FROM users WHERE email='market@stockpilot.demo'");
          String representative;
          if (old.isEmpty())
            representative =
                accounts
                    .createPrivileged(
                        admin,
                        "market@stockpilot.demo",
                        "Demo@123",
                        "Nusrat Jahan",
                        Role.MARKET_REPRESENTATIVE)
                    .getId();
          else {
            if (!old.get(0).get("role").equals("MARKET_REPRESENTATIVE"))
              throw new IllegalStateException("Existing account collision; no account overwritten");
            representative = old.get(0).get("id").toString();
          }
          for (int i = 0; i < 2; i++)
            reporting.assign(representative, markets.get(i), admin, true, at);
          long began = System.nanoTime();
          List<Object[]> batch = new ArrayList<>(1000);
          String sql =
              "INSERT OR IGNORE INTO"
                  + " market_observations(id,product_id,market_id,price_type,provenance,observed_on,price_micro_bdt,unit,source,source_reference,verified,created_by,created_at,status)"
                  + " VALUES(?,?,?,?,'SIMULATED',?,?,'KG','SYNTHETIC UNIVERSITY DEMO V5','Invented"
                  + " deterministic prices; not live market data',0,?,?,'ACTIVE')";
          for (int m = 0; m < markets.size(); m++)
            for (int p = 0; p < products.size(); p++)
              for (int day = 0; day < 180; day++)
                for (String type : List.of("WHOLESALE", "RETAIL")) {
                  String date = start.plusDays(day).toString(),
                      product = products.get(p).get("id").toString(),
                      market = markets.get(m);
                  batch.add(
                      new Object[] {
                        key(product + market + type + date),
                        product,
                        market,
                        type,
                        date,
                        MarketDemoGenerator.priceMicro(
                            ((Number) products.get(p).get("basePaisa")).longValue(),
                            p,
                            m,
                            day,
                            type.equals("RETAIL")),
                        admin,
                        at
                      });
                  if (batch.size() == 1000) {
                    jdbc.batchUpdate(sql, batch);
                    batch.clear();
                  }
                }
          if (!batch.isEmpty()) jdbc.batchUpdate(sql, batch);
          long count =
              jdbc.queryForObject(
                  "SELECT COUNT(*) FROM market_observations WHERE provenance='SIMULATED' AND"
                      + " observed_on BETWEEN ? AND ?",
                  Long.class,
                  start.toString(),
                  end.toString());
          jdbc.update(
              "INSERT INTO market_seed_versions VALUES(5,?,?,?,?)",
              at,
              start.toString(),
              end.toString(),
              count);
          reporting.event(
              "market-seed-v5",
              admin,
              "DEMO_MARKET_UPGRADE",
              at,
              Map.of(
                  "markets",
                  markets.size(),
                  "products",
                  products.size(),
                  "observations",
                  count,
                  "generationMillis",
                  (System.nanoTime() - began) / 1000000));
        });
  }
}
