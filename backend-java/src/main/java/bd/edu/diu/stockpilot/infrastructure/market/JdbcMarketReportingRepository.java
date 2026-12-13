package bd.edu.diu.stockpilot.infrastructure.market;

import bd.edu.diu.stockpilot.api.dto.CatalogResponses;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.repository.CatalogRepository;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

public final class JdbcMarketReportingRepository extends SqlMarketReportingRepository {
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transactions;
  private final JsonMapper json;
  private final AccountService accounts;
  private final CatalogRepository catalog;

  public JdbcMarketReportingRepository(
      JdbcTemplate jdbc,
      TransactionTemplate transactions,
      JsonMapper json,
      AccountService accounts,
      CatalogRepository catalog) {
    this.jdbc = jdbc;
    this.transactions = transactions;
    this.json = json;
    this.accounts = accounts;
    this.catalog = catalog;
  }

  @Override
  protected List<Map<String, Object>> query(String sql, Object... values) {
    return jdbc.queryForList(sql, values);
  }

  @Override
  protected void execute(String sql, Object... values) {
    jdbc.update(sql, values);
  }

  @Override
  protected String encode(Object value) {
    return json.writeValueAsString(value);
  }

  @SuppressWarnings("unchecked")
  @Override
  protected Map<String, Object> decode(String value) {
    return json.readValue(value, Map.class);
  }

  @Override
  public <T> T transaction(Supplier<T> action) {
    return transactions.execute(status -> action.get());
  }

  @Override protected long activeRepresentatives(){return ((Number)query("SELECT COUNT(*) n FROM users WHERE role='MARKET_REPRESENTATIVE' AND status='ACTIVE'").get(0).get("n")).longValue();}
  @Override
  public Map<String, Object> user(String id) {
    var result =
        query("SELECT id,email,display_name AS displayName,role,status FROM users WHERE id=?", id);
    if (result.isEmpty())
      throw new bd.edu.diu.stockpilot.service.market.MarketReportingException(
          404, "Account unavailable");
    return result.get(0);
  }

  @Override
  public List<Map<String, Object>> catalog(String kind) {
    List<Map<String, Object>> result = new ArrayList<>();
    if (kind.equals("markets")) {
      for (var row : query("SELECT * FROM market_locations ORDER BY name")) {
        row = new LinkedHashMap<>(row);
        decorate(kind, row);
        result.add(row);
      }
      return result;
    }
    for (int page = 0; ; page++) {
      var filter = new CatalogFilter(null, null, null, null, null, page, 100, "name");
      if (kind.equals("products")) {
        var rows = catalog.products(filter);
        for (var item : rows.getItems()) {
          Map<String, Object> row = new LinkedHashMap<>(CatalogResponses.product(item).getFields());
          decorate(kind, row);
          result.add(row);
        }
        if (rows.getItems().size() < 100) break;
      } else if (kind.equals("product-categories")) {
        var rows = catalog.categories(filter);
        for (var item : rows.getItems()) {
          Map<String, Object> row =
              new LinkedHashMap<>(CatalogResponses.category(item).getFields());
          decorate(kind, row);
          result.add(row);
        }
        if (rows.getItems().size() < 100) break;
      } else throw new IllegalArgumentException("Unknown localized catalog");
    }
    return result;
  }
}
