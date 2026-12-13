package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;

import bd.edu.diu.stockpilot.StockPilotApplication;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.Forecast;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.application.market.MarketApplicationService;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

final class V5DemoUpgradeTest {
  ConfigurableApplicationContext start(Path root, int version) {
    return new SpringApplication(StockPilotApplication.class)
        .run(
            "--spring.profiles.active=dev,demo,test",
            "--stockpilot.demo.enabled=true",
            "--stockpilot.demo.project-root=" + root,
            "--stockpilot.database.path=" + root.resolve("database/demo/stockpilot-demo.sqlite3"),
            "--stockpilot.database.target-version=" + version,
            "--stockpilot.bootstrap.enabled=true",
            "--STOCKPILOT_AI_ENABLED=false",
            "--STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED=false",
            "--STOCKPILOT_CREDENTIAL_MASTER_KEY="
                + Base64.getEncoder().encodeToString(new byte[32]),
            "--server.port=0");
  }

  @Test
  void upgradeAndRestartRetainBusinessDataAndSupplyCompleteForecastWindows() throws Exception {
    Path parent = Path.of("target/test-databases");
    Files.createDirectories(parent);
    Path root = Files.createTempDirectory(parent, "v5-demo-").toAbsolutePath();
    Files.writeString(root.resolve("AGENTS.md"), "Isolated fixture");
    Files.createDirectories(root.resolve("backend-java"));
    Files.writeString(root.resolve("backend-java/pom.xml"), "Isolated fixture");
    Map<String, List<Map<String, Object>>> preserved = new LinkedHashMap<>();
    List<String> tables =
        List.of(
            "users",
            "storage_batches",
            "stock_releases",
            "sales_transactions",
            "owned_inventory",
            "owned_sales",
            "market_forecasts",
            "market_observations",
            "user_ai_settings");
    try (var c = start(root, 10)) {
      var jdbc = c.getBean(JdbcTemplate.class);
      String admin =
          jdbc.queryForObject("SELECT id FROM users WHERE role='SYSTEM_ADMIN'", String.class);
      c.getBean(UserAISettingsService.class).save(admin, "synthetic-v5-retained-key-not-real");
      for (String table : tables)
        preserved.put(table, jdbc.queryForList("SELECT * FROM " + table + " ORDER BY rowid"));
    }
    long begun = System.nanoTime();
    int count;
    try (var c = start(root, 11)) {
      var jdbc = c.getBean(JdbcTemplate.class);
      System.out.println(
          "V5 web startup/upgrade milliseconds=" + (System.nanoTime() - begun) / 1000000);
      for (String table : tables)
        for (var original : preserved.get(table)) {
          Object id = original.get(table.equals("user_ai_settings") ? "user_id" : "id");
          assertEquals(
              original,
              jdbc.queryForMap(
                  "SELECT * FROM "
                      + table
                      + " WHERE "
                      + (table.equals("user_ai_settings") ? "user_id" : "id")
                      + "=?",
                  id),
              table);
        }
      assertEquals(
          24,
          jdbc.queryForObject(
              "SELECT count(*) FROM market_seed_members WHERE kind='markets'", Integer.class));
      assertEquals(
          30,
          jdbc.queryForObject(
              "SELECT count(*) FROM market_seed_members WHERE kind='products'", Integer.class));
      var coverage =
          jdbc.queryForList(
              "SELECT market_id,product_id,price_type,count(*) n FROM market_observations WHERE"
                  + " provenance='SIMULATED' AND status='ACTIVE' GROUP BY"
                  + " market_id,product_id,price_type");
      assertEquals(24 * 30 * 2, coverage.size());
      for (var row : coverage) assertEquals(180, ((Number) row.get("n")).intValue());
      count = jdbc.queryForObject("SELECT count(*) FROM market_observations", Integer.class);
      assertEquals(259200, count);
      var seed = jdbc.queryForMap("SELECT * FROM market_seed_versions WHERE version=5");
      System.out.println(
          "V5 web observations="
              + count
              + " dates="
              + seed.get("start_on")
              + ".."
              + seed.get("end_on"));
      String
          admin =
              jdbc.queryForObject("SELECT id FROM users WHERE role='SYSTEM_ADMIN'", String.class),
          product =
              jdbc.queryForObject(
                  "SELECT record_id FROM market_seed_members WHERE kind='products' AND"
                      + " code='Mustard Seed'",
                  String.class),
          market =
              jdbc.queryForObject(
                  "SELECT record_id FROM market_seed_members WHERE kind='markets' AND code='Kawran"
                      + " Bazar'",
                  String.class);
      for (String algorithm :
          List.of("SIMPLE_MOVING_AVERAGE", "WEIGHTED_MOVING_AVERAGE", "LINEAR_REGRESSION")) {
        var body = new Forecast();
        body.setProductId(product);
        body.setMarketId(market);
        body.setPriceType("WHOLESALE");
        body.setProvenance(DataProvenance.SIMULATED);
        body.setAlgorithm(algorithm);
        body.setCutoff(LocalDate.parse(seed.get("end_on").toString()));
        body.setWindowDays(30);
        body.setHorizonDays(7);
        body.setMaximumRatio(new BigDecimal("4"));
        var result =
            c.getBean(MarketApplicationService.class)
                .generate(admin, body, UUID.randomUUID().toString());
        assertNotNull(result.get("predictedPriceBdtPerKg"), result.toString());
        assertEquals(30, ((List<?>) result.get("inputSources")).size());
      }
      assertTrue(jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
    }
    try (var c = start(root, 11)) {
      assertEquals(
          count,
          c.getBean(JdbcTemplate.class)
              .queryForObject("SELECT count(*) FROM market_observations", Integer.class));
      assertEquals(
          1,
          c.getBean(JdbcTemplate.class)
              .queryForObject("SELECT count(*) FROM market_seed_versions", Integer.class));
    }
  }
}
