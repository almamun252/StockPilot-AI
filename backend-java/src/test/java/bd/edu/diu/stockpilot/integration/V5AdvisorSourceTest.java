package bd.edu.diu.stockpilot.integration;

import static org.junit.jupiter.api.Assertions.*;

import bd.edu.diu.stockpilot.api.dto.AdvisorRequest;
import bd.edu.diu.stockpilot.application.advisor.AdvisorContextBuilder;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;

final class V5AdvisorSourceTest {
  @Test
  void contextFollowsExplicitForecastSourceAndRejectsMixedOrigins() throws Exception {
    try (var f = new Phase12Fixture()) {
      f.history();
      new bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner(
              f.server.context.getBean(javax.sql.DataSource.class), true, 11)
          .migrate();
      String actual =
          f.market.generate(f.owner, f.forecast("LINEAR_REGRESSION"), f.key()).get("id").toString();
      for (int i = 0; i < 30; i++) {
        var observation = f.observation(f.today.minusDays(29 - i), "60", DataProvenance.SIMULATED);
        observation.setVerified(false);
        f.market.create(f.server.adminId, observation, f.key());
      }
      var forecast = f.forecast("LINEAR_REGRESSION");
      forecast.setProvenance(DataProvenance.SIMULATED);
      String simulated = f.market.generate(f.owner, forecast, f.key()).get("id").toString();
      var body = new AdvisorRequest();
      body.setForecastIds(List.of(simulated));
      body.setTransportBdt(BigDecimal.ZERO);
      body.setHandlingBdt(BigDecimal.ZERO);
      body.setOtherCostBdt(BigDecimal.ZERO);
      var builder = f.server.context.getBean(AdvisorContextBuilder.class);
      var facts = builder.build(f.owner, f.batch, body).getFacts();
      assertEquals("SIMULATED_WITH_CALCULATED_FORECASTS", facts.get("provenance"));
      @SuppressWarnings("unchecked")
      var history = (List<Map<String, Object>>) facts.get("historicalPrices");
      assertEquals(30, history.size());
      for (var row : history)
        assertEquals(
            0, new BigDecimal(row.get("priceBdtPerKg").toString()).compareTo(new BigDecimal("60")));
      body.setForecastIds(List.of(actual, simulated));
      assertThrows(IllegalArgumentException.class, () -> builder.build(f.owner, f.batch, body));
    }
  }
}
