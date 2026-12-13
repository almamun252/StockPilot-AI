package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;

import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.market.MarketIntelligenceService;
import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.service.market.*;
import java.util.*;
import org.junit.jupiter.api.Test;

final class V5MarketIntelligenceTest {
  @Test
  void migrationAndReportingPreservePermissionsAndHistory() throws Exception {
    try (var f = new Phase12Fixture()) {
      var c = f.server.context;
      new bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner(
              c.getBean(javax.sql.DataSource.class), true, 11)
          .migrate();
      var report = c.getBean(MarketPriceReportingService.class);
      var accounts = c.getBean(AccountService.class);
      String rep =
          accounts
              .createPrivileged(
                  f.server.adminId,
                  f.email(),
                  HttpTestServer.TEST_PASSWORD,
                  "Reporter",
                  Role.MARKET_REPRESENTATIVE)
              .getId();
      var body = new LinkedHashMap<String, Object>();
      body.put("marketId", f.marketId);
      body.put("observedOn", f.today.toString());
      body.put(
          "rows",
          List.of(Map.of("productId", f.product, "priceType", "WHOLESALE", "priceBdtPerKg", "40")));
      assertThrows(MarketReportingException.class, () -> report.submit(rep, body, f.key(), true));
      report.assign(
          f.server.adminId,
          Map.of("representativeId", rep, "marketId", f.marketId, "active", true),
          f.key());
      String key = f.key();
      var result = report.submit(rep, body, key, true);
      assertEquals(
          f.server.json.writeValueAsString(result),
          f.server.json.writeValueAsString(report.submit(rep, body, key, true)));
      assertTrue(((List<?>) result.get("errors")).isEmpty());
      @SuppressWarnings("unchecked")
      var saved = ((List<Map<String, Object>>) result.get("saved")).get(0);
      String id = saved.get("id").toString();
      assertEquals(
          1,
          f.jdbc.queryForObject(
              "SELECT count(*) FROM market_observations WHERE id=? AND verified=0",
              Integer.class,
              id));
      report.review(
          f.server.adminId, id, Map.of("action", "VERIFY", "reason", "Reviewed sample"), f.key());
      var conflict = report.submit(rep, body, f.key(), true);
      @SuppressWarnings("unchecked")
      var candidate = ((List<Map<String, Object>>) conflict.get("saved")).get(0);
      assertEquals("CONFLICT", candidate.get("state"));
      report.review(
          f.server.adminId,
          candidate.get("id").toString(),
          Map.of("action", "VERIFY", "reason", "Corrected sample"),
          f.key());
      assertEquals(
          "RETRACTED",
          f.jdbc.queryForObject(
              "SELECT status FROM market_observations WHERE id=?", String.class, id));
      assertFalse(report.history(f.server.adminId, id).isEmpty());
      report.assign(
          f.server.adminId,
          Map.of("representativeId", rep, "marketId", f.marketId, "active", false),
          f.key());
      assertThrows(MarketReportingException.class, () -> report.submit(rep, body, key, true));
      assertTrue(f.jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
      assertEquals(
          1,
          f.jdbc.queryForObject(
              "SELECT count(*) FROM storage_batches WHERE id=?", Integer.class, f.batch));
      var catalog = c.getBean(MarketIntelligenceService.class);
      catalog.save(
          f.server.adminId,
          "products",
          f.product,
          Map.of(
              "metadataOnly",
              true,
              "nameEn",
              "Test crop",
              "nameBn",
              "পরীক্ষার ফসল",
              "active",
              true),
          f.key());
      assertEquals(
          1, ((List<?>) catalog.list(rep, "products", "পরীক্ষার", 0, 100).get("items")).size());
    }
  }

  @Test
  void draftsPartialValidationUnavailableAndAnomalyConfirmation() throws Exception {
    try (var f = new Phase12Fixture()) {
      var c = f.server.context;
      new bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner(
              c.getBean(javax.sql.DataSource.class), true, 11)
          .migrate();
      var service = c.getBean(MarketPriceReportingService.class);
      String admin = f.server.adminId;
      String date = f.today.minusDays(1).toString();
      Map<String, Object> good =
          Map.of("productId", f.product, "priceType", "WHOLESALE", "priceBdtPerKg", "40");
      var draft =
          service.submit(
              admin,
              Map.of("marketId", f.marketId, "observedOn", date, "rows", List.of(good)),
              f.key(),
              false);
      assertEquals(1, ((List<?>) draft.get("saved")).size());
      assertEquals(
          0, f.jdbc.queryForObject("SELECT count(*) FROM market_observations", Integer.class));
      var partial =
          service.submit(
              admin,
              Map.of(
                  "marketId",
                  f.marketId,
                  "observedOn",
                  date,
                  "rows",
                  List.of(
                      good,
                      Map.of("productId", f.product, "priceType", "RETAIL", "priceBdtPerKg", "0"))),
              f.key(),
              true);
      assertEquals(true, partial.get("partial"));
      assertEquals(1, ((List<?>) partial.get("errors")).size());
      Map<String, Object> anomaly = new LinkedHashMap<>(good);
      anomaly.put("priceBdtPerKg", "600");
      String today = f.today.toString();
      var body = new LinkedHashMap<String, Object>();
      body.put("marketId", f.marketId);
      body.put("observedOn", today);
      body.put("rows", List.of(anomaly));
      assertEquals(1, ((List<?>) service.submit(admin, body, f.key(), true).get("errors")).size());
      anomaly.put("confirmedAnomaly", true);
      anomaly.put("reason", "Isolated unusual price confirmed");
      assertEquals(1, ((List<?>) service.submit(admin, body, f.key(), true).get("saved")).size());
      var unavailable =
          service.submit(
              admin,
              Map.of(
                  "marketId",
                  f.marketId,
                  "observedOn",
                  today,
                  "rows",
                  List.of(
                      Map.of(
                          "productId",
                          f.product,
                          "priceType",
                          "RETAIL",
                          "availability",
                          "UNAVAILABLE"))),
              f.key(),
              true);
      assertTrue(((List<?>) unavailable.get("errors")).isEmpty());
      assertEquals(
          0,
          f.jdbc.queryForObject(
              "SELECT count(*) FROM market_observations WHERE price_type='RETAIL'", Integer.class));
      for (String invalid : List.of("-1", "0", "NaN", "1.1234567")) {
        var row = new LinkedHashMap<>(good);
        row.put("priceBdtPerKg", invalid);
        assertEquals(
            1,
            ((List<?>)
                    service
                        .submit(
                            admin,
                            Map.of(
                                "marketId", f.marketId, "observedOn", today, "rows", List.of(row)),
                            f.key(),
                            true)
                        .get("errors"))
                .size());
      }
      assertThrows(
          IllegalArgumentException.class,
          () ->
              service.submit(
                  admin,
                  Map.of(
                      "marketId",
                      f.marketId,
                      "observedOn",
                      f.today.plusDays(1).toString(),
                      "rows",
                      List.of(good)),
                  f.key(),
                  true));
      assertThrows(
          MarketReportingException.class,
          () ->
              service.review(
                  admin,
                  UUID.randomUUID().toString(),
                  Map.of("action", "VERIFY", "reason", "Not a report"),
                  f.key()));
    }
  }
}
