package bd.edu.diu.stockpilot.infrastructure.persistence;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import javax.sql.DataSource;
import org.springframework.core.io.ClassPathResource;

public final class SchemaMigrationRunner {
  private static final List<String> MIGRATIONS =
      List.of(
          "db/migration/V001__accounts.sql",
          "db/migration/V002__session_revision.sql",
          "db/migration/V003__catalog_and_facilities.sql",
          "db/migration/V004__deposits_and_inventory.sql",
          "db/migration/V005__billing_and_quality.sql",
          "db/migration/V006__withdrawals_and_sales.sql",
          "db/migration/V007__market_data_and_forecasts.sql",
          "db/migration/V008__advisor_recommendations.sql",
          "db/migration/V009__user_ai_settings.sql",
          "db/migration/V010__owned_storage_and_care.sql",
          "db/migration/V011__market_intelligence.sql",
          "db/migration/V012__market_administration.sql",
          "db/migration/V013__warehouse_booking.sql",
          "db/migration/V014__product_conversations.sql",
          "db/migration/V015__gemini_model_preferences.sql");
  public static final int CURRENT_VERSION = 15;
  private final int targetVersion;
  private final DataSource dataSource;
  private final boolean enabled;

  // Preserve the original account-only API for existing tests/tools; server explicitly selects
  // latest.
  public SchemaMigrationRunner(DataSource dataSource, boolean enabled) {
    this(dataSource, enabled, 2);
  }

  public SchemaMigrationRunner(DataSource dataSource, boolean enabled, int targetVersion) {
    if (targetVersion < 2 || targetVersion > CURRENT_VERSION) {
      throw new IllegalArgumentException("Unsupported migration target");
    }
    this.dataSource = dataSource;
    this.enabled = enabled;
    this.targetVersion = targetVersion;
  }

  public void migrate() {
    try (Connection connection = dataSource.getConnection()) {
      // SQLite requires constraint-table rebuilds with FKs disabled outside the transaction.
      // Validate all references before commit and restore connection enforcement in finally.
      if (targetVersion >= 11) {
        try (Statement settings = connection.createStatement()) {
          settings.execute("PRAGMA foreign_keys=OFF");
          settings.execute("PRAGMA legacy_alter_table=ON");
        }
      }
      connection.setAutoCommit(false); // SQLiteConfig selects IMMEDIATE for this transaction.
      try {
        boolean known;
        try (Statement statement = connection.createStatement();
            ResultSet rows =
                statement.executeQuery(
                    "SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND"
                        + " name='schema_migrations'")) {
          known = rows.next() && rows.getInt(1) == 1;
        }
        if (!known) {
          if (!enabled) {
            throw new IllegalStateException("Database is not initialized; migrations are disabled");
          }
          try (Statement statement = connection.createStatement();
              ResultSet rows =
                  statement.executeQuery(
                      "SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name NOT LIKE"
                          + " 'sqlite_%'")) {
            if (rows.next() && rows.getInt(1) != 0) {
              throw new IllegalStateException("Refusing to adopt an unversioned existing database");
            }
          }
          try (Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TABLE schema_migrations(version INTEGER PRIMARY KEY,description TEXT NOT"
                    + " NULL,checksum TEXT NOT NULL,applied_at TEXT NOT NULL) STRICT");
          }
        }
        Map<Integer, String> applied = new HashMap<>();
        try (Statement statement = connection.createStatement();
            ResultSet rows =
                statement.executeQuery(
                    "SELECT version,checksum FROM schema_migrations ORDER BY version")) {
          while (rows.next()) {
            applied.put(rows.getInt(1), rows.getString(2));
          }
        }
        for (Integer version : applied.keySet()) {
          if (version < 1 || version > targetVersion) {
            throw new IllegalStateException("Unknown database migration version");
          }
        }
        boolean missingEarlier = false;
        for (int index = 0; index < targetVersion; index++) {
          int version = index + 1;
          String resource = MIGRATIONS.get(index);
          byte[] bytes;
          try (var input = new ClassPathResource(resource).getInputStream()) {
            bytes = input.readAllBytes();
          }
          String checksum =
              HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
          if (applied.containsKey(version)) {
            if (missingEarlier || !checksum.equals(applied.get(version))) {
              throw new IllegalStateException("Migration checksum/order mismatch");
            }
          } else {
            missingEarlier = true;
            if (!enabled) {
              throw new IllegalStateException("Database schema requires explicit migration");
            }
            String script = new String(bytes, StandardCharsets.UTF_8);
            for (String sql : script.split("(?m)^-- statement\\s*$")) {
              if (!sql.isBlank()) {
                try (Statement statement = connection.createStatement()) {
                  statement.execute(sql);
                }
              }
            }
            try (PreparedStatement statement =
                connection.prepareStatement("INSERT INTO schema_migrations VALUES (?,?,?,?)")) {
              statement.setInt(1, version);
              statement.setString(2, resource);
              statement.setString(3, checksum);
              statement.setString(4, Instant.now().toString());
              statement.executeUpdate();
            }
          }
        }
        try (Statement statement = connection.createStatement();
            ResultSet rows = statement.executeQuery("PRAGMA foreign_key_check")) {
          if (rows.next()) {
            throw new IllegalStateException("Database foreign-key integrity check failed");
          }
        }
        connection.commit();
      } catch (Exception error) {
        connection.rollback();
        throw new IllegalStateException("Safe database initialization/verification failed", error);
      } finally {
        if (targetVersion >= 11) {
          connection.setAutoCommit(true);
          try (Statement settings = connection.createStatement()) {
            settings.execute("PRAGMA foreign_keys=ON");
            settings.execute("PRAGMA legacy_alter_table=OFF");
          }
        }
      }
    } catch (SQLException error) {
      throw new IllegalStateException("Cannot access configured database", error);
    }
  }
}
