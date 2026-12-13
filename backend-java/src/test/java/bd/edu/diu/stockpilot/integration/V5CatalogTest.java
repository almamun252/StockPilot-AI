package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;

import bd.edu.diu.stockpilot.application.market.MarketIntelligenceService;
import bd.edu.diu.stockpilot.service.market.MarketReportingException;
import java.util.*;
import org.junit.jupiter.api.Test;

final class V5CatalogTest {
  @Test
  void localizedCreationAndRetryKeepOneRecord() throws Exception {
    try (var server = new HttpTestServer("stockpilot.database.target-version=11")) {
      var catalog = server.context.getBean(MarketIntelligenceService.class);
      var input =
          Map.<String, Object>of(
              "nameEn",
              "Isolated test market",
              "nameBn",
              "পরীক্ষার বাজার",
              "regionEn",
              "Dhaka",
              "regionBn",
              "ঢাকা",
              "district",
              "Dhaka",
              "location",
              "Dhaka",
              "active",
              true);
      String key = UUID.randomUUID().toString();
      var saved = catalog.save(server.adminId, "markets", null, input, key);
      assertEquals(saved, catalog.save(server.adminId, "markets", null, input, key));
      assertEquals(
          1,
          ((List<?>) catalog.list(server.adminId, "markets", "পরীক্ষার", 0, 100).get("items"))
              .size());
      var changed = new LinkedHashMap<>(input);
      changed.put("nameEn", "Different input");
      assertThrows(
          MarketReportingException.class,
          () -> catalog.save(server.adminId, "markets", null, changed, key));
    }
  }
}
