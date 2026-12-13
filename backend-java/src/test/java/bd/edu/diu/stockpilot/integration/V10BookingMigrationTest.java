package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;

import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.application.inventory.BookingService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

final class V10BookingMigrationTest {
  @Test
  void upgradePreservesLegacyApplicationsWithoutCreatingBookingTerms() throws Exception {
    var root = new V6MarketUpgradeTest().root();
    var server = new V5DemoUpgradeTest();
    String requestId, owner;
    List<Map<String, Object>> original;
    try (var previous = server.start(root, 12)) {
      var jdbc = previous.getBean(JdbcTemplate.class);
      String admin = account(jdbc, "admin"), manager = account(jdbc, "manager");
      owner = account(jdbc, "farmer");
      String crop =
          jdbc.queryForObject("SELECT id FROM products WHERE name='Potato'", String.class);
      var warehouse =
          previous
              .getBean(CatalogService.class)
              .saveWarehouse(
                  admin,
                  null,
                  manager,
                  "Booking migration fixture",
                  "Tangail",
                  "Isolated test",
                  true,
                  "v10FixtureWarehouse");
      var request =
          previous
              .getBean(IntakeService.class)
              .submit(
                  owner,
                  crop,
                  warehouse.getDomain().getId(),
                  new BigDecimal("20"),
                  LocalDate.of(2020, 1, 1),
                  true,
                  null,
                  StorageType.REFRIGERATED,
                  null,
                  null,
                  "",
                  "v10LegacyRequest");
      requestId = request.getId();
      original = jdbc.queryForList("SELECT * FROM storage_requests WHERE id=?", requestId);
      assertEquals(
          0,
          jdbc.queryForObject(
              "SELECT count(*) FROM sqlite_schema WHERE name='booking_plans'", Integer.class));
    }
    try (var current = server.start(root, 13)) {
      var jdbc = current.getBean(JdbcTemplate.class);
      assertEquals(
          original, jdbc.queryForList("SELECT * FROM storage_requests WHERE id=?", requestId));
      assertTrue(jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
      assertEquals(
          13, jdbc.queryForObject("SELECT max(version) FROM schema_migrations", Integer.class));
      var view = current.getBean(BookingService.class).detail(owner, requestId);
      assertEquals("SUBMITTED", view.get("status"));
      assertFalse(view.containsKey("terms"));
      assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM booking_plans", Integer.class));
    }
  }

  private String account(JdbcTemplate jdbc, String prefix) {
    return jdbc.queryForObject(
        "SELECT id FROM users WHERE email=?", String.class, prefix + "@stockpilot.demo");
  }
}
