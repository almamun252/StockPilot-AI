package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.application.experience.ExperienceService;
import bd.edu.diu.stockpilot.application.market.MarketIntelligenceService;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.service.market.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

final class V6MarketUpgradeTest {
  String digest(JdbcTemplate jdbc) throws Exception {
    var hash = MessageDigest.getInstance("SHA-256");
    jdbc.query(
        "SELECT * FROM market_observations ORDER BY id",
        (org.springframework.jdbc.core.RowCallbackHandler)
            row -> {
              for (int i = 1; i <= row.getMetaData().getColumnCount(); i++)
                hash.update(
                    (Objects.toString(row.getObject(i), "<null>") + "\u0000")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            });
    return HexFormat.of().formatHex(hash.digest());
  }

  Path root() throws Exception {
    Path parent = Path.of("target/test-databases");
    Files.createDirectories(parent);
    Path root = Files.createTempDirectory(parent, "v6-").toAbsolutePath();
    Files.writeString(root.resolve("AGENTS.md"), "Isolated fixture");
    Files.createDirectories(root.resolve("backend-java"));
    Files.writeString(root.resolve("backend-java/pom.xml"), "fixture");
    return root;
  }

  @Test
  void backedUpUpgradePreservesUserWorkCredentialsSettingsAndEveryObservation() throws Exception {
    Path root = root();
    var fixture = new V5DemoUpgradeTest();
    String hash, marketPassword, admin, marketAdmin, kept;
    List<Map<String, Object>> settings;
    try (var c = fixture.start(root, 11)) {
      var jdbc = c.getBean(JdbcTemplate.class);
      hash = digest(jdbc);
      admin =
          jdbc.queryForObject(
              "SELECT id FROM users WHERE email='admin@stockpilot.demo'", String.class);
      marketAdmin =
          jdbc.queryForObject(
              "SELECT id FROM users WHERE email='market@stockpilot.demo'", String.class);
      marketPassword =
          jdbc.queryForObject(
              "SELECT password_hash FROM users WHERE id=?", String.class, marketAdmin);
      c.getBean(UserAISettingsService.class).save(admin, "isolated-not-a-real-api-key");
      settings = jdbc.queryForList("SELECT * FROM user_ai_settings");
      kept = jdbc.queryForObject("SELECT id FROM personal_locations LIMIT 1", String.class);
      jdbc.update(
          "UPDATE personal_locations SET name='Owner modified location',version=version+1 WHERE"
              + " id=?",
          kept);
      jdbc.update(
          "INSERT INTO audit_events VALUES(?,?,'OWNER_CHANGE','location',?,?,?,'Focused fixture')",
          UUID.randomUUID().toString(),
          admin,
          kept,
          "2030-01-01T00:00:00Z",
          UUID.randomUUID().toString());
      jdbc.update(
          "INSERT INTO personal_locations SELECT ?,owner_id,'User-created"
              + " sentinel',storage_type,description,environment,capacity_grams,temperature_centi,humidity_centi,ventilation,daily_paisa,active,0"
              + " FROM personal_locations WHERE id=?",
          UUID.randomUUID().toString(),
          kept);
    }
    try (var c = fixture.start(root, 12)) {
      var jdbc = c.getBean(JdbcTemplate.class);
      assertEquals(hash, digest(jdbc));
      assertEquals(
          259200, jdbc.queryForObject("SELECT COUNT(*) FROM market_observations", Integer.class));
      assertEquals(
          marketPassword,
          jdbc.queryForObject(
              "SELECT password_hash FROM users WHERE id=?", String.class, marketAdmin));
      assertEquals(
          "MARKET_ADMIN",
          jdbc.queryForObject("SELECT role FROM users WHERE id=?", String.class, marketAdmin));
      assertEquals(settings, jdbc.queryForList("SELECT * FROM user_ai_settings"));
      assertEquals(
          "Owner modified location",
          jdbc.queryForObject(
              "SELECT name FROM personal_locations WHERE id=?", String.class, kept));
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM personal_locations WHERE name='User-created sentinel'",
              Integer.class));
      var maintenance = jdbc.queryForMap("SELECT * FROM local_maintenance_runs WHERE version=6");
      assertTrue(Files.size(Path.of(maintenance.get("backup_path").toString())) > 0);
      assertNotEquals("{}", maintenance.get("removed_json"));
      System.out.println(
          "V6 web cleanup removed="
              + maintenance.get("removed_json")
              + " retained="
              + maintenance.get("retained_json"));
      assertTrue(jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
      assertThrows(Exception.class, () -> jdbc.update("DELETE FROM audit_events"));
      var accounts = c.getBean(AccountService.class);
      String rep =
          accounts
              .createPrivileged(
                  marketAdmin,
                  "v6-rep@fixture.test",
                  "FocusedPassword123",
                  "Isolated representative",
                  Role.MARKET_REPRESENTATIVE)
              .getId();
      assertThrows(
          AccountException.class,
          () ->
              accounts.createPrivileged(
                  marketAdmin,
                  "bad@fixture.test",
                  "FocusedPassword123",
                  "Escalation",
                  Role.MARKET_ADMIN));
      assertThrows(AccountException.class, () -> accounts.getUser(marketAdmin, admin));
      assertTrue(
          accounts.listUsers(marketAdmin, null, null, null, 0, 100, "email").getItems().stream()
              .allMatch(u -> u.getRole() == Role.MARKET_REPRESENTATIVE));
      var reporting = c.getBean(MarketPriceReportingService.class);
      String market = jdbc.queryForObject("SELECT id FROM market_locations LIMIT 1", String.class),
          product = jdbc.queryForObject("SELECT id FROM products LIMIT 1", String.class);
      var body =
          Map.<String, Object>of(
              "marketId",
              market,
              "observedOn",
              java.time.LocalDate.now(java.time.ZoneId.of("Asia/Dhaka")).toString(),
              "rows",
              List.of(
                  Map.of("productId", product, "priceType", "WHOLESALE", "priceBdtPerKg", "44")));
      assertThrows(
          MarketReportingException.class,
          () -> reporting.submit(rep, body, UUID.randomUUID().toString(), true));
      reporting.assign(
          marketAdmin,
          Map.of("representativeId", rep, "marketId", market, "active", true),
          UUID.randomUUID().toString());
      var submission = reporting.submit(rep, body, UUID.randomUUID().toString(), true);
      assertTrue(((List<?>) submission.get("errors")).isEmpty());
      reporting.assign(
          marketAdmin,
          Map.of("representativeId", rep, "marketId", market, "active", false),
          UUID.randomUUID().toString());
      assertThrows(
          MarketReportingException.class,
          () -> reporting.submit(rep, body, UUID.randomUUID().toString(), true));
      var experiences = c.getBean(ExperienceService.class);
      @SuppressWarnings("unchecked")
      var prices =
          (List<Map<String, Object>>)
              experiences.marketPrices(marketAdmin, market, "WHOLESALE", "AUTO").get("items");
      var selected =
          prices.stream().filter(p -> product.equals(p.get("productId"))).findFirst().orElseThrow();
      assertEquals("ACTUAL", selected.get("provenance"));
      assertEquals("UNAVAILABLE", selected.get("direction"));
      assertFalse(experiences.marketComparisons(marketAdmin, product, "WHOLESALE").isEmpty());
      assertThrows(
          MarketReportingException.class,
          () ->
              c.getBean(MarketIntelligenceService.class)
                  .save(
                      marketAdmin,
                      "products",
                      product,
                      Map.of("metadataOnly", true, "nameEn", "Denied"),
                      UUID.randomUUID().toString()));
      accounts.createPrivileged(
          admin,
          "new-market-admin@fixture.test",
          "FocusedPassword123",
          "Second market administrator",
          Role.MARKET_ADMIN);
    }
    try (var c = fixture.start(root, 12)) {
      assertEquals(
          1,
          c.getBean(JdbcTemplate.class)
              .queryForObject("SELECT COUNT(*) FROM local_maintenance_runs", Integer.class));
    }
  }

  @Test
  void freshDatabaseCreatesCatalogAndPricesWithoutBusinessActivity() throws Exception {
    try (var c = new V5DemoUpgradeTest().start(root(), 12)) {
      var jdbc = c.getBean(JdbcTemplate.class);
      for (String table :
          List.of(
              "storage_requests",
              "storage_batches",
              "owned_inventory",
              "invoices",
              "sales_transactions"))
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class), table);
      assertEquals(
          259200, jdbc.queryForObject("SELECT COUNT(*) FROM market_observations", Integer.class));
      assertEquals(
          1,
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM users WHERE role='MARKET_ADMIN'", Integer.class));
    }
  }
}
