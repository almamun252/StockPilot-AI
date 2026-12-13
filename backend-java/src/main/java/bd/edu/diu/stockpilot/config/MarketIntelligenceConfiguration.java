package bd.edu.diu.stockpilot.config;

import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.application.market.*;
import bd.edu.diu.stockpilot.infrastructure.demo.*;
import bd.edu.diu.stockpilot.infrastructure.market.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.market.*;
import java.math.BigDecimal;
import java.time.Clock;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class MarketIntelligenceConfiguration {
  @Bean
  public MarketReportingRepository marketReportingRepository(
      JdbcTemplate jdbc,
      TransactionTemplate tx,
      JsonMapper json,
      AccountService accounts,
      CatalogRepository catalog) {
    return new JdbcMarketReportingRepository(jdbc, tx, json, accounts, catalog);
  }

  @Bean
  public MarketPriceReportingService marketPriceReportingService(
      MarketReportingRepository repository,
      Clock clock,
      DemoEnvironment demo,
      Environment environment) {
    return new MarketPriceReportingService(
        repository,
        clock,
        demo.enabled(),
        new BigDecimal(environment.getProperty("stockpilot.market.anomaly-threshold", "0.5")));
  }

  @Bean
  public MarketIntelligenceService marketIntelligenceService(
      MarketReportingRepository repository,
      AccountService accounts,
      CatalogService catalog,
      MarketApplicationService markets,
      JsonMapper json) {
    return new MarketIntelligenceService(repository, accounts, catalog, markets, json);
  }

  @Bean(initMethod = "initialize")
  public MarketDemoUpgrade marketDemoUpgrade(
      DemoDataInitializer original,
      DemoEnvironment demo,
      JdbcTemplate jdbc,
      TransactionTemplate tx,
      JsonMapper json,
      AccountService accounts,
      CatalogService catalog,
      MarketReportingRepository reporting) {
    return new MarketDemoUpgrade(demo, jdbc, tx, json, accounts, catalog, reporting);
  }

  @Bean(initMethod = "initialize")
  public V6DemoMaintenance v6DemoMaintenance(
      MarketDemoUpgrade prior,
      DemoEnvironment demo,
      JdbcTemplate jdbc,
      TransactionTemplate tx,
      JsonMapper json) {
    return new V6DemoMaintenance(demo, jdbc, tx, json);
  }
}
