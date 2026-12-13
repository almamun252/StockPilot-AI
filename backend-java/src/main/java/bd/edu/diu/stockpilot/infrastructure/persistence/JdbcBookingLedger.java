package bd.edu.diu.stockpilot.infrastructure.persistence;

import bd.edu.diu.stockpilot.repository.BookingLedger;
import bd.edu.diu.stockpilot.service.BookingTerms;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Isolates additive booking persistence from the original intake repositories. */
public final class JdbcBookingLedger implements BookingLedger {
  private final JdbcTemplate jdbc;
  private final JsonMapper json;
  private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {};

  public JdbcBookingLedger(JdbcTemplate jdbc, JsonMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  private boolean installed() {
    return jdbc.queryForObject(
            "SELECT count(*) FROM sqlite_schema WHERE type='table' AND name='booking_plans'",
            Integer.class)
        == 1;
  }

  public Map<String, Object> plan(String id) {
    if (!installed()) return new LinkedHashMap<>();
    return jdbc.query(
        "SELECT * FROM booking_plans WHERE request_id=?",
        rows -> {
          if (!rows.next()) return new LinkedHashMap<>();
          Map<String, Object> value = json.readValue(rows.getString("data"), OBJECT);
          value.put("phase", rows.getString("phase"));
          value.put("sourceStockId", rows.getString("source_stock_id"));
          return value;
        },
        id);
  }

  public void save(
      String id, String source, long committed, String phase, Map<String, Object> details) {
    jdbc.update(
        """
        INSERT INTO booking_plans(request_id,source_stock_id,committed_grams,phase,data)
        VALUES(?,?,?,?,?)
        ON CONFLICT(request_id) DO UPDATE SET committed_grams=excluded.committed_grams,
            phase=excluded.phase,data=excluded.data
        """,
        id,
        source,
        committed,
        phase,
        json.writeValueAsString(details));
  }

  public void event(String id, String actor, String action, Instant at, Map<String, Object> data) {
    jdbc.update(
        "INSERT INTO booking_events(request_id,actor_id,event,occurred_at,details)"
            + " VALUES(?,?,?,?,?)",
        id,
        actor,
        action,
        at.toString(),
        json.writeValueAsString(data));
  }

  public List<Map<String, Object>> history(String id) {
    return jdbc.query(
        "SELECT event,occurred_at,details FROM booking_events WHERE request_id=? ORDER BY sequence",
        (row, index) ->
            Map.of(
                "event",
                row.getString("event"),
                "occurredAt",
                row.getString("occurred_at"),
                "details",
                json.readValue(row.getString("details"), OBJECT)),
        id);
  }

  public List<String> activeForOwner(String owner) {
    if (!installed()) return List.of();
    return jdbc.query(
        "SELECT r.id FROM storage_requests r JOIN booking_plans b ON b.request_id=r.id WHERE"
            + " r.owner_id=? AND r.status IN ('SUBMITTED','DEPOSITED') AND b.phase IN"
            + " ('CONSENTED','STORED')",
        (row, index) -> row.getString(1),
        owner);
  }

  public long committedGrams(String stock, String excluding) {
    if (!installed()) return 0;
    return jdbc.queryForObject(
        """
        SELECT COALESCE(sum(p.committed_grams),0)
        FROM booking_plans p JOIN storage_requests r ON r.id=p.request_id
        WHERE p.source_stock_id=? AND p.request_id<>? AND r.status IN ('SUBMITTED','APPROVED')
        """,
        Long.class,
        stock,
        excluding == null ? "" : excluding);
  }

  public TransferAllocation transferCost(
      String request,
      String source,
      String owner,
      String product,
      String actor,
      BigDecimal moved,
      Instant at) {
    Map<String, Object> stock =
        jdbc.queryForMap(
            "SELECT remaining_grams,remaining_cost_paisa,costs_complete FROM owned_inventory WHERE"
                + " id=? AND owner_id=? AND product_id=? AND location_id IS NOT NULL",
            source,
            owner,
            product);
    long remaining = ((Number) stock.get("remaining_grams")).longValue();
    long grams = moved.movePointRight(3).longValueExact();
    if (grams > remaining - committedGrams(source, request))
      throw new IllegalArgumentException("Transfer exceeds available personal stock");
    long cost = ((Number) stock.get("remaining_cost_paisa")).longValue();
    BigDecimal allocated =
        BookingTerms.transferCost(
            BigDecimal.valueOf(remaining, 3), BigDecimal.valueOf(cost, 2), moved);
    jdbc.update(
        "UPDATE owned_inventory SET remaining_grams=?,remaining_cost_paisa=?,version=version+1"
            + " WHERE id=?",
        remaining - grams,
        cost - allocated.movePointRight(2).longValueExact(),
        source);
    event(
        request,
        actor,
        "TRANSFER_COMPLETED",
        at,
        Map.of("quantityKg", moved.toPlainString(), "allocatedCostBdt", allocated.toPlainString()));
    return new TransferAllocation(
        allocated, ((Number) stock.get("costs_complete")).intValue() == 1);
  }
}
