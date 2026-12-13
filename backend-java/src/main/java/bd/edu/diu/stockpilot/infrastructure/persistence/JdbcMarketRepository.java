package bd.edu.diu.stockpilot.infrastructure.persistence;

import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import bd.edu.diu.stockpilot.repository.MarketRepository;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Parameterized persistence implements the replaceable market repository boundary. */
public final class JdbcMarketRepository implements MarketRepository {
  private final JdbcTemplate jdbc;

  public JdbcMarketRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  private List<Map<String, Object>> reporting(List<Map<String, Object>> rows) {
    if (rows.isEmpty()
        || jdbc.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE name='market_reports'", Integer.class)
            == 0) return rows;
    List<Object> ids = new ArrayList<>();
    for (var row : rows) ids.add(row.get("id"));
    Map<String, Map<String, Object>> reports = new HashMap<>();
    for (var row :
        jdbc.queryForList(
            "SELECT observation_id,verification,demo_environment FROM market_reports WHERE"
                + " observation_id IN ("
                + String.join(",", Collections.nCopies(ids.size(), "?"))
                + ")",
            ids.toArray())) reports.put(row.get("observation_id").toString(), row);
    for (var row : rows) {
      var report = reports.get(row.get("id").toString());
      row.put("origin", "SIMULATED".equals(row.get("provenance")) ? "GENERATED" : "REPORTED");
      row.put(
          "verification",
          report == null
              ? ("SIMULATED".equals(row.get("provenance")) ? "SIMULATED" : "MANUALLY_ATTESTED")
              : report.get("verification"));
      row.put("demo_environment", report == null ? 0 : report.get("demo_environment"));
    }
    return rows;
  }

  private Map<String, Object> required(List<Map<String, Object>> rows) {
    if (rows.isEmpty()) {
      throw new AccountException(AccountException.Kind.NOT_FOUND, "Market resource not found");
    }
    return rows.get(0);
  }

  @Override
  public Map<String, Object> market(String id) {
    return required(jdbc.queryForList("SELECT * FROM market_locations WHERE id=?", id));
  }

  @Override
  public List<Map<String, Object>> markets(String district, int page, int size) {
    return district == null
        ? jdbc.queryForList(
            "SELECT * FROM market_locations ORDER BY district,name,id LIMIT ? OFFSET ?",
            size,
            page * size)
        : jdbc.queryForList(
            "SELECT * FROM market_locations WHERE district=? ORDER BY name,id LIMIT ? OFFSET ?",
            district,
            size,
            page * size);
  }

  @Override
  public void saveMarket(
      String id, String name, String location, String district, String actor, Instant at) {
    jdbc.update(
        "INSERT INTO market_locations VALUES (?,?,?,?,?,?)",
        id,
        name,
        location,
        district,
        actor,
        at.toString());
  }

  @Override
  public Map<String, Object> observation(String id) {
    return required(
        reporting(jdbc.queryForList("SELECT * FROM market_observations WHERE id=?", id)));
  }

  private List<Object> args(
      String product,
      String market,
      String type,
      DataProvenance provenance,
      LocalDate from,
      LocalDate to) {
    return new ArrayList<>(
        List.of(product, market, type, provenance.name(), from.toString(), to.toString()));
  }

  private static final String SERIES =
      " FROM market_observations WHERE product_id=? AND market_id=? AND price_type=? AND"
          + " provenance=? AND observed_on>=? AND observed_on<=?";

  @Override
  public List<Map<String, Object>> observations(
      String product,
      String market,
      String type,
      DataProvenance provenance,
      LocalDate from,
      LocalDate to,
      boolean retracted,
      int page,
      int size) {
    var args = args(product, market, type, provenance, from, to);
    args.add(size);
    args.add(page * size);
    return reporting(
        jdbc.queryForList(
            "SELECT *"
                + SERIES
                + (retracted ? "" : " AND status='ACTIVE'")
                + " ORDER BY observed_on DESC,id LIMIT ? OFFSET ?",
            args.toArray()));
  }

  @Override
  public List<Map<String, Object>> series(
      String product,
      String market,
      String type,
      DataProvenance provenance,
      LocalDate from,
      LocalDate to) {
    return reporting(
        jdbc.queryForList(
            "SELECT *" + SERIES + " AND status='ACTIVE' ORDER BY observed_on,id LIMIT 3661",
            args(product, market, type, provenance, from, to).toArray()));
  }

  @Override
  public boolean duplicate(
      String product, String market, String type, DataProvenance provenance, LocalDate date) {
    return jdbc.queryForObject(
            "SELECT COUNT(*) FROM market_observations WHERE product_id=? AND market_id=? AND"
                + " price_type=? AND provenance=? AND observed_on=? AND status='ACTIVE'",
            Integer.class,
            product,
            market,
            type,
            provenance.name(),
            date.toString())
        > 0;
  }

  @Override
  public void saveObservation(
      String id,
      MarketPriceRecord row,
      String type,
      String source,
      String reference,
      boolean verified,
      String actor,
      Instant at) {
    jdbc.update(
        "INSERT INTO"
            + " market_observations(id,product_id,market_id,price_type,provenance,observed_on,price_micro_bdt,unit,source,source_reference,verified,created_by,created_at)"
            + " VALUES (?,?,?,?,?,?,?,'KG',?,?,?,?,?)",
        id,
        row.getProductId(),
        row.getMarket(),
        type,
        row.getProvenance().name(),
        row.getBusinessDate().toString(),
        row.getPricePerKg().movePointRight(6).longValueExact(),
        source,
        reference,
        verified ? 1 : 0,
        actor,
        at.toString());
  }

  @Override
  public void retract(String id, String reason, String actor, Instant at) {
    if (jdbc.update(
            "UPDATE market_observations SET"
                + " status='RETRACTED',retracted_by=?,retracted_at=?,retraction_reason=? WHERE id=?"
                + " AND status='ACTIVE'",
            actor,
            at.toString(),
            reason,
            id)
        != 1) {
      throw new AccountException(AccountException.Kind.CONFLICT, "Observation already retracted");
    }
  }

  @Override
  public void saveImport(
      String id,
      String actor,
      Instant at,
      String sha,
      int accepted,
      List<Map<String, Object>> errors) {
    jdbc.update(
        "INSERT INTO market_imports VALUES (?,?,?,?,?,?)",
        id,
        actor,
        at.toString(),
        sha,
        accepted,
        errors.size());
    for (var row : errors) {
      jdbc.update(
          "INSERT INTO market_import_errors VALUES (?,?,?)", id, row.get("row"), row.get("reason"));
    }
  }

  @Override
  public Map<String, Object> importResult(String id) {
    var result =
        new LinkedHashMap<>(
            required(jdbc.queryForList("SELECT * FROM market_imports WHERE id=?", id)));
    result.put(
        "errors",
        jdbc.queryForList(
            "SELECT row_number,reason FROM market_import_errors WHERE import_id=? ORDER BY"
                + " row_number",
            id));
    return result;
  }

  @Override
  public void saveForecast(String id, Map<String, Object> data, List<String> inputs) {
    jdbc.update(
        "INSERT INTO market_forecasts VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,'NOT_EVALUATED')",
        id,
        data.get("product"),
        data.get("market"),
        data.get("type"),
        data.get("provenance"),
        data.get("generated"),
        data.get("cutoff"),
        data.get("target"),
        data.get("micro"),
        data.get("algorithm"),
        data.get("window"),
        data.get("horizon"),
        data.get("ratio"),
        data.get("actor"));
    for (String input : inputs) {
      jdbc.update("INSERT INTO market_forecast_inputs VALUES (?,?)", id, input);
    }
  }

  @Override
  public Map<String, Object> forecast(String id) {
    return required(jdbc.queryForList("SELECT * FROM market_forecasts WHERE id=?", id));
  }

  @Override
  public List<Map<String, Object>> forecasts(
      String product, String market, String type, DataProvenance provenance, int page, int size) {
    return jdbc.queryForList(
        "SELECT * FROM market_forecasts WHERE product_id=? AND market_id=? AND price_type=? AND"
            + " provenance=? ORDER BY generated_at DESC,id LIMIT ? OFFSET ?",
        product,
        market,
        type,
        provenance.name(),
        size,
        page * size);
  }

  @Override
  public List<Map<String, Object>> forecastInputs(String id) {
    return reporting(
        jdbc.queryForList(
            "SELECT o.* FROM market_forecast_inputs f JOIN market_observations o ON"
                + " o.id=f.observation_id WHERE f.forecast_id=? ORDER BY o.observed_on",
            id));
  }
}
