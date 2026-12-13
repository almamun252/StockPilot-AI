package bd.edu.diu.stockpilot.infrastructure.market;

import bd.edu.diu.stockpilot.repository.MarketReportingRepository;
import bd.edu.diu.stockpilot.service.market.MarketReportingException;
import java.util.*;

/** Shared SQL adapter logic. JDBC/Android subclasses provide parameter binding and transactions. */
public abstract class SqlMarketReportingRepository implements MarketReportingRepository {
  protected abstract List<Map<String, Object>> query(String sql, Object... values);

  protected abstract void execute(String sql, Object... values);

  protected abstract String encode(Object value);

  protected abstract Map<String, Object> decode(String value);

  protected Map<String, Object> first(List<Map<String, Object>> rows) {
    return rows.isEmpty() ? new LinkedHashMap<>() : new LinkedHashMap<>(rows.get(0));
  }

  @Override
  public List<Map<String, Object>> assignments(String representative) {
    return representative == null
        ? query("SELECT * FROM market_assignments ORDER BY market_id,representative_id")
        : query(
            "SELECT * FROM market_assignments WHERE representative_id=? ORDER BY market_id",
            representative);
  }

  @Override
  public boolean assigned(String representative, String market) {
    return !query(
            "SELECT 1 FROM market_assignments WHERE representative_id=? AND market_id=? AND"
                + " active=1",
            representative,
            market)
        .isEmpty();
  }

  @Override
  public void assign(
      String representative, String market, String actor, boolean active, String at) {
    execute(
        "INSERT INTO market_assignments VALUES(?,?,?,?,?) ON CONFLICT(representative_id,market_id)"
            + " DO UPDATE SET"
            + " assigned_by=excluded.assigned_by,assigned_at=excluded.assigned_at,active=excluded.active",
        representative,
        market,
        actor,
        at,
        active ? 1 : 0);
  }

  @Override
  public List<Map<String, Object>> reportPage(String representative, int page) {
    String sql =
        "SELECT * FROM market_reports "
            + (representative == null ? "" : "WHERE submitted_by=? ")
            + "ORDER BY submitted_at DESC,id DESC LIMIT 100 OFFSET ?";
    return representative == null ? query(sql, page * 100) : query(sql, representative, page * 100);
  }

  @Override
  public List<Map<String, Object>> coverage(String day) {
    return query(
        "SELECT market_id, MAX(observed_on) latest_on, COUNT(DISTINCT CASE WHEN observed_on=? THEN"
            + " product_id END) products_today, SUM(CASE WHEN observed_on=? AND"
            + " price_type='WHOLESALE' THEN 1 ELSE 0 END) wholesale_today, SUM(CASE WHEN"
            + " observed_on=? AND price_type='RETAIL' THEN 1 ELSE 0 END) retail_today FROM"
            + " market_observations WHERE provenance='ACTUAL' AND status='ACTIVE' AND"
            + " observed_on<=? GROUP BY market_id",
        day,
        day,
        day,
        day);
  }

  @Override
  public List<Map<String, Object>> reports(String representative) {
    return representative == null
        ? query("SELECT * FROM market_reports ORDER BY submitted_at DESC,id DESC LIMIT 1000")
        : query(
            "SELECT * FROM market_reports WHERE submitted_by=? ORDER BY submitted_at DESC,id DESC"
                + " LIMIT 1000",
            representative);
  }

  @Override
  public Map<String, Object> dailyCounts(String representative, String day) {
    String sql =
        "SELECT COUNT(DISTINCT market_id||'|'||product_id) products,COUNT(DISTINCT"
            + " market_id||'|'||product_id||'|'||price_type) entries FROM market_reports WHERE"
            + " observed_on=? AND state='PUBLISHED'";
    return first(
        representative == null
            ? query(
                sql + " AND market_id IN (SELECT market_id FROM market_assignments WHERE active=1)",
                day)
            : query(
                sql
                    + " AND submitted_by=? AND market_id IN (SELECT market_id FROM"
                    + " market_assignments WHERE representative_id=? AND active=1)",
                day,
                representative,
                representative));
  }

  protected abstract long activeRepresentatives();

  @Override
  public Map<String, Object> marketMetrics(String day) {
    Map<String, Object> result =
        new LinkedHashMap<>(
            first(
                query(
                    "SELECT COUNT(DISTINCT market_id) updatedMarkets FROM market_observations WHERE"
                        + " provenance='ACTUAL' AND status='ACTIVE' AND observed_on=?",
                    day)));
    result.put("activeRepresentatives", activeRepresentatives());
    result.put(
        "pendingCorrections",
        first(query("SELECT COUNT(*) n FROM market_reports WHERE state='CONFLICT'")).get("n"));
    result.put(
        "draftCount",
        first(query("SELECT COUNT(*) n FROM market_reports WHERE state='DRAFT'")).get("n"));
    return result;
  }

  @Override
  public Map<String, Object> reportForObservation(String id) {
    return first(query("SELECT * FROM market_reports WHERE observation_id=?", id));
  }

  @Override
  public Map<String, Object> report(String id) {
    var row = first(query("SELECT * FROM market_reports WHERE id=?", id));
    if (row.isEmpty()) throw new MarketReportingException(404, "Market report not found");
    return row;
  }

  private String assignments(String[] columns) {
    List<String> values = new ArrayList<>();
    for (String column : columns) values.add(column + "=?");
    return String.join(",", values);
  }

  @Override
  public void saveReport(Map<String, Object> row, boolean create) {
    String[] columns = {
      "market_id",
      "product_id",
      "price_type",
      "observed_on",
      "price_micro",
      "availability",
      "source_note",
      "submitted_by",
      "submitted_at",
      "state",
      "verification",
      "demo_environment",
      "observation_id",
      "corrects",
      "reason",
      "reviewed_by",
      "reviewed_at"
    };
    List<Object> args = new ArrayList<>();
    for (String field : columns) args.add(row.get(field));
    args.add(row.get("id"));
    if (create)
      execute(
          "INSERT INTO market_reports("
              + String.join(",", columns)
              + ",id) VALUES("
              + String.join(",", Collections.nCopies(args.size(), "?"))
              + ")",
          args.toArray());
    else
      execute("UPDATE market_reports SET " + assignments(columns) + " WHERE id=?", args.toArray());
  }

  @Override
  public Map<String, Object> observation(String id) {
    var row = first(query("SELECT * FROM market_observations WHERE id=?", id));
    if (row.isEmpty()) throw new MarketReportingException(404, "Observation not found");
    return row;
  }

  @Override
  public Map<String, Object> effective(
      String product, String market, String type, String date, String provenance) {
    return first(
        query(
            "SELECT * FROM market_observations WHERE product_id=? AND market_id=? AND price_type=?"
                + " AND observed_on=? AND provenance=? AND status='ACTIVE'",
            product,
            market,
            type,
            date,
            provenance));
  }

  @Override
  public Map<String, Object> latest(
      String product, String market, String type, String date, String provenance) {
    return first(
        query(
            "SELECT * FROM market_observations WHERE product_id=? AND market_id=? AND price_type=?"
                + " AND observed_on<=? AND provenance=? AND status='ACTIVE' ORDER BY observed_on"
                + " DESC LIMIT 1",
            product,
            market,
            type,
            date,
            provenance));
  }

  @Override
  public Map<String, Object> previous(String product, String market, String type, String date) {
    return first(
        query(
            "SELECT * FROM market_observations WHERE product_id=? AND market_id=? AND price_type=?"
                + " AND observed_on<? AND provenance='ACTUAL' AND status='ACTIVE' ORDER BY"
                + " observed_on DESC LIMIT 1",
            product,
            market,
            type,
            date));
  }

  @Override
  public void activate(Map<String, Object> report, String actor, String at) {
    execute(
        "INSERT INTO"
            + " market_observations(id,product_id,market_id,price_type,provenance,observed_on,price_micro_bdt,unit,source,source_reference,verified,created_by,created_at,status)"
            + " VALUES(?,?,?,?,'ACTUAL',?,?,'KG',?,?,0,?,?,'ACTIVE')",
        report.get("id"),
        report.get("product_id"),
        report.get("market_id"),
        report.get("price_type"),
        report.get("observed_on"),
        report.get("price_micro"),
        report.get("demo_environment").toString().equals("1")
            ? "REPORTED DEMO SAMPLE"
            : "REPRESENTATIVE REPORT",
        report.get("source_note"),
        actor,
        at);
  }

  @Override
  public void retract(String observation, String actor, String at, String reason) {
    execute(
        "UPDATE market_observations SET"
            + " status='RETRACTED',retracted_by=?,retracted_at=?,retraction_reason=? WHERE id=? AND"
            + " status='ACTIVE'",
        actor,
        at,
        reason,
        observation);
  }

  @Override
  public void event(
      String record, String actor, String action, String at, Map<String, Object> details) {
    execute(
        "INSERT INTO market_report_events VALUES(?,?,?,?,?,?)",
        UUID.randomUUID().toString(),
        record,
        actor,
        action,
        at,
        encode(details));
  }

  @Override
  public List<Map<String, Object>> events(String record) {
    return query(
        "SELECT * FROM market_report_events WHERE record_id=? ORDER BY at DESC,rowid DESC", record);
  }

  @Override
  public Map<String, Object> receipt(String actor, String key) {
    var row =
        first(
            query(
                "SELECT * FROM market_reporting_receipts WHERE actor_id=? AND request_key=?",
                actor,
                key));
    if (!row.isEmpty()) row.put("result", decode(row.get("result_json").toString()));
    return row;
  }

  @Override
  public void receipt(String actor, String key, String fingerprint, Map<String, Object> result) {
    execute(
        "INSERT INTO market_reporting_receipts VALUES(?,?,?,?)",
        actor,
        key,
        fingerprint,
        encode(result));
  }

  @Override
  public void localize(String kind, String id, Map<String, Object> names) {
    execute(
        "INSERT INTO"
            + " catalog_localizations(kind,record_id,name_en,name_bn,region_en,region_bn,active)"
            + " VALUES(?,?,?,?,?,?,?) ON CONFLICT(kind,record_id) DO UPDATE SET"
            + " name_en=excluded.name_en,name_bn=excluded.name_bn,region_en=excluded.region_en,region_bn=excluded.region_bn,active=excluded.active",
        kind,
        id,
        names.get("nameEn"),
        names.get("nameBn"),
        names.get("regionEn"),
        names.get("regionBn"),
        Boolean.FALSE.equals(names.get("active")) ? 0 : 1);
  }

  protected void decorate(String kind, Map<String, Object> row) {
    // Presentation identity follows the persisted seed membership, even after a translated rename.
    if (kind.equals("products")) {
      var membership =
          first(
              query(
                  "SELECT code FROM market_seed_members WHERE kind=? AND record_id=?",
                  kind,
                  row.get("id")));
      row.put("catalogKey", membership.get("code"));
    }
    var localized =
        first(
            query(
                "SELECT * FROM catalog_localizations WHERE kind=? AND record_id=?",
                kind,
                row.get("id")));
    row.put("nameEn", localized.isEmpty() ? row.get("name") : localized.get("name_en"));
    row.put("nameBn", localized.get("name_bn"));
    row.put("regionEn", localized.get("region_en"));
    row.put("regionBn", localized.get("region_bn"));
    if (!localized.isEmpty() && kind.equals("markets"))
      row.put(
          "active",
          Integer.valueOf(1).equals(localized.get("active"))
              || Long.valueOf(1).equals(localized.get("active")));
  }
}
