package bd.edu.diu.stockpilot.infrastructure.demo;

import bd.edu.diu.stockpilot.service.demo.SeedCleanupPlanner;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * One-time, locally authorized demo maintenance; never changes market observations or credentials.
 */
public final class V6DemoMaintenance {
  private final DemoEnvironment demo;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final JsonMapper json;

  public V6DemoMaintenance(
      DemoEnvironment demo, JdbcTemplate jdbc, TransactionTemplate tx, JsonMapper json) {
    this.demo = demo;
    this.jdbc = jdbc;
    this.tx = tx;
    this.json = json;
  }

  private static final List<String> TABLES =
      List.of(
          "storage_requests",
          "intake_inspections",
          "stock_deposits",
          "storage_batches",
          "stock_movements",
          "storage_request_events",
          "invoices",
          "storage_charges",
          "invoice_items",
          "invoice_payments",
          "quality_inspections",
          "notifications",
          "billing_runs",
          "withdrawal_requests",
          "stock_releases",
          "sale_intents",
          "sales_transactions",
          "withdrawal_events",
          "market_forecasts",
          "market_forecast_inputs",
          "advisor_contexts",
          "advisor_context_forecasts",
          "advisor_recommendations",
          "advisor_jobs",
          "advisor_usage",
          "personal_locations",
          "owned_inventory",
          "owned_conditions",
          "owned_expenses",
          "owned_sales",
          "owned_movements",
          "warehouse_expenses",
          "v3_projections",
          "v3_ai_jobs",
          "v3_notifications");
  private static final List<String> TIMES =
      List.of(
          "created_at",
          "generated_at",
          "submitted_at",
          "requested_at",
          "deposited_at",
          "inspected_at",
          "observed_at",
          "occurred_at",
          "recorded_at",
          "paid_at",
          "ends_at",
          "at");

  private String timestamp(Map<String, Object> row) {
    for (String column : TIMES) if (row.get(column) != null) return row.get(column).toString();
    return null;
  }

  public void initialize() {
    if (!demo.enabled()
        || jdbc.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE name='local_maintenance_runs'",
                Integer.class)
            == 0
        || jdbc.queryForObject(
                "SELECT COUNT(*) FROM local_maintenance_runs WHERE version=6", Integer.class)
            > 0) return;
    String backup =
        jdbc.execute(
            (ConnectionCallback<String>)
                connection -> {
                  try {
                    Path directory = demo.database().getParent().resolve("recovery");
                    Files.createDirectories(directory);
                    Path destination =
                        directory.resolve("stockpilot-before-v6-" + UUID.randomUUID() + ".sqlite3");
                    try (PreparedStatement statement =
                        connection.prepareStatement("VACUUM INTO ?")) {
                      statement.setString(1, destination.toString());
                      statement.execute();
                    }
                    if (!Files.isRegularFile(destination) || Files.size(destination) == 0)
                      throw new SQLException("Recovery backup was not completed");
                    return destination.toString();
                  } catch (java.io.IOException error) {
                    throw new SQLException("Recovery backup failed", error);
                  }
                });
    tx.executeWithoutResult(
        status -> {
          if (jdbc.queryForObject(
                  "SELECT COUNT(*) FROM local_maintenance_runs WHERE version=6", Integer.class)
              > 0) return;
          long before = jdbc.queryForObject("SELECT COUNT(*) FROM market_observations", Long.class);
          String initialized =
              jdbc.queryForObject("SELECT initialized_on FROM demo_seed WHERE id=1", String.class);
          LocalDate day = LocalDate.parse(initialized);
          String accountTime =
              day.minusDays(30)
                  .atTime(12, 0)
                  .atZone(ZoneId.of("Asia/Dhaka"))
                  .toInstant()
                  .toString();
          Set<String> seedUsers = new HashSet<>();
          for (var row :
              jdbc.queryForList(
                  "SELECT id FROM users WHERE created_at=? AND email LIKE '%@stockpilot.demo'",
                  accountTime)) seedUsers.add(row.get("id").toString());
          Set<String> seedTimes = new HashSet<>();
          for (int offset : new int[] {-30, -20, -10, -5, -1})
            seedTimes.add(
                day.plusDays(offset)
                    .atTime(12, 0)
                    .atZone(ZoneId.of("Asia/Dhaka"))
                    .toInstant()
                    .toString());
          var originalMarkets =
              jdbc.queryForList(
                  "SELECT m.created_at FROM market_locations m JOIN users u ON u.id=m.created_by"
                      + " WHERE lower(m.location)='synthetic demonstration location' AND"
                      + " u.email='admin@stockpilot.demo' AND u.created_at=?",
                  accountTime);
          boolean reliable = originalMarkets.size() == 8;
          Set<String> initializationTimes = new HashSet<>();
          for (var row : originalMarkets) initializationTimes.add(row.get("created_at").toString());
          if (initializationTimes.size() != 1) reliable = false;
          if (reliable) seedTimes.addAll(initializationTimes);
          else seedUsers.clear();
          Set<String> auditedSeeds = new HashSet<>(), changed = new HashSet<>();
          var audits = jdbc.queryForList("SELECT entity_id,actor_id,occurred_at FROM audit_events");
          for (var row : audits)
            if (seedUsers.contains(row.get("actor_id"))
                && seedTimes.contains(row.get("occurred_at")))
              auditedSeeds.add(row.get("entity_id").toString());
          for (var row : audits)
            if (!seedTimes.contains(row.get("occurred_at")))
              changed.add(row.get("entity_id").toString());
          Map<String, Map<String, Object>> all = new LinkedHashMap<>();
          Map<String, String> kind = new HashMap<>();
          Set<String> known = new HashSet<>();
          for (String table : TABLES)
            for (var row : jdbc.queryForList("SELECT rowid AS cleanup_rowid,* FROM " + table)) {
              String id =
                  row.get("id") == null
                      ? table + ":" + row.get("cleanup_rowid")
                      : row.get("id").toString();
              all.put(id, row);
              kind.put(id, table);
              Set<String> references = SeedCleanupPlanner.references(row);
              boolean actor = false;
              for (String reference : references) if (seedUsers.contains(reference)) actor = true;
              if (reliable
                  && (auditedSeeds.contains(id) || seedTimes.contains(timestamp(row)) && actor))
                known.add(id);
            }
          boolean expanded;
          do {
            expanded = false;
            for (var entry : all.entrySet()) {
              if (known.contains(entry.getKey())) continue;
              String time = timestamp(entry.getValue());
              boolean safeTime =
                  seedTimes.contains(time)
                      || time == null
                          && Set.of(
                                  "invoice_items",
                                  "market_forecast_inputs",
                                  "advisor_context_forecasts")
                              .contains(kind.get(entry.getKey()));
              if (!safeTime) continue;
              for (String reference : SeedCleanupPlanner.references(entry.getValue()))
                if (known.contains(reference)) {
                  known.add(entry.getKey());
                  expanded = true;
                  break;
                }
            }
          } while (expanded);
          List<SeedCleanupPlanner.Record> records = new ArrayList<>();
          for (var entry : all.entrySet())
            records.add(
                new SeedCleanupPlanner.Record(
                    entry.getKey(),
                    kind.get(entry.getKey()),
                    known.contains(entry.getKey()),
                    !changed.contains(entry.getKey()) && entry.getValue().get("read_at") == null,
                    SeedCleanupPlanner.references(entry.getValue())));
          Set<String> external = new HashSet<>();
          for (String table : List.of("idempotency_requests")) {
            for (var row : jdbc.queryForList("SELECT * FROM " + table))
              if (!seedTimes.contains(timestamp(row)))
                external.addAll(SeedCleanupPlanner.references(row));
          }
          var plan = new SeedCleanupPlanner().plan(records, external);
          Map<String, Integer> removed = new LinkedHashMap<>(), retained = new LinkedHashMap<>();
          for (String table : TABLES) {
            int count = 0;
            for (String value : kind.values()) if (value.equals(table)) count++;
            count -= plan.getRemovable().getOrDefault(table, List.of()).size();
            if (count > 0) retained.put(table, count);
          }
          jdbc.execute("PRAGMA defer_foreign_keys=ON");
          List<Map<String, Object>> triggers = new ArrayList<>();
          for (String table : plan.getRemovable().keySet())
            triggers.addAll(
                jdbc.queryForList(
                    "SELECT name,sql FROM sqlite_master WHERE type='trigger' AND tbl_name=? AND"
                        + " upper(sql) LIKE '%BEFORE DELETE%'",
                    table));
          for (var trigger : triggers) {
            String name = trigger.get("name").toString();
            if (!name.matches("[A-Za-z0-9_]+"))
              throw new IllegalStateException("Unrecognized retention trigger");
            jdbc.execute("DROP TRIGGER [" + name + "]");
          }
          for (var entry : plan.getRemovable().entrySet()) {
            int count = 0;
            for (String id : entry.getValue())
              count +=
                  jdbc.update(
                      "DELETE FROM " + entry.getKey() + " WHERE rowid=?",
                      all.get(id).get("cleanup_rowid"));
            // Cascaded children are already gone when their explicit delete runs.
            removed.put(entry.getKey(), entry.getValue().size());
          }
          for (var trigger : triggers) jdbc.execute(trigger.get("sql").toString());
          if (!jdbc.queryForList("PRAGMA foreign_key_check").isEmpty()
              || before
                  != jdbc.queryForObject("SELECT COUNT(*) FROM market_observations", Long.class))
            throw new IllegalStateException(
                "Cleanup integrity check failed; transaction rolled back");
          jdbc.update(
              "UPDATE users SET role='MARKET_ADMIN',authentication_version=authentication_version+1"
                  + " WHERE email='market@stockpilot.demo' AND role='MARKET_REPRESENTATIVE'");
          jdbc.update(
              "INSERT INTO local_maintenance_runs VALUES(6,?,?,?,?,?)",
              Instant.now().toString(),
              backup,
              json.writeValueAsString(removed),
              json.writeValueAsString(retained),
              "OWNER_AUTHORIZED_LOCAL_V6_UPGRADE");
        });
  }
}
