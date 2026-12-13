package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import bd.edu.diu.stockpilot.repository.MarketReportingRepository;
import org.junit.jupiter.api.Test;

final class V7CatalogPresentationTest {
  @Test void imageIdentitySurvivesTranslatedNamesWithoutChangingBusinessRecords() throws Exception {
    try (var fixture = new Phase12Fixture()) {
      var context = fixture.server.context;
      new SchemaMigrationRunner(context.getBean(javax.sql.DataSource.class), true, 12).migrate();
      var repository = context.getBean(MarketReportingRepository.class);
      assertNull(repository.catalog("products").stream().filter(p -> p.get("id").equals(fixture.product)).findFirst().orElseThrow().get("catalogKey"));
      fixture.jdbc.update("INSERT INTO market_seed_members VALUES('products',?,'Potato')", fixture.product);
      fixture.jdbc.update("INSERT INTO catalog_localizations VALUES('products',?,'Renamed crop','নতুন নাম',NULL,NULL,1)", fixture.product);
      var original = fixture.jdbc.queryForMap("SELECT * FROM products WHERE id=?", fixture.product);
      var row = repository.catalog("products").stream().filter(p -> p.get("id").equals(fixture.product)).findFirst().orElseThrow();
      assertEquals("Potato", row.get("catalogKey"));
      assertEquals("নতুন নাম", row.get("nameBn"));
      assertEquals(original, fixture.jdbc.queryForMap("SELECT * FROM products WHERE id=?", fixture.product));
    }
  }
}
