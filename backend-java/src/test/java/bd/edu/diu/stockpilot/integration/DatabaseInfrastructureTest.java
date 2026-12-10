package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.config.DatabaseConfiguration;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import javax.sql.DataSource;
import java.nio.file.*;
import java.sql.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseInfrastructureTest {
    private DataSource database() throws Exception {
        Path root=Path.of("target/test-databases");
        Files.createDirectories(root);
        Path file=Files.createTempDirectory(root,"migration-").resolve("accounts.sqlite3").toAbsolutePath();
        StandardEnvironment environment=new StandardEnvironment();
        TestPropertyValues.of("stockpilot.database.path="+file,"stockpilot.database.allow-create=true").applyTo(environment);
        return new DatabaseConfiguration().dataSource(environment);
    }
    private JdbcTemplate migrate(DataSource source) {
        new SchemaMigrationRunner(source,true).migrate();
        return new JdbcTemplate(source);
    }
    @Test void repeatedMigrationPreservesDataAndHasOnlyAccountTables() throws Exception {
        DataSource source=database(); JdbcTemplate jdbc=migrate(source);
        insert(jdbc,UUID.randomUUID().toString(),"fixture@example.invalid");
        new SchemaMigrationRunner(source,true).migrate();
        new SchemaMigrationRunner(source,false).migrate();
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM users",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM schema_migrations",Integer.class));
        assertEquals(5,jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name NOT LIKE 'sqlite_%'",Integer.class));
    }
    @Test void checksumTamperingAndUnknownVersionsFailClosed() throws Exception {
        DataSource source=database(); JdbcTemplate jdbc=migrate(source);
        jdbc.update("UPDATE schema_migrations SET checksum='tampered' WHERE version=1");
        assertThrows(IllegalStateException.class,()->new SchemaMigrationRunner(source,true).migrate());
        DataSource other=database(); JdbcTemplate second=migrate(other);
        second.update("INSERT INTO schema_migrations VALUES (99,'unknown','unknown','2026-12-10T00:00:00Z')");
        assertThrows(IllegalStateException.class,()->new SchemaMigrationRunner(other,true).migrate());
    }
    @Test void unversionedExistingDatabaseIsNeverAdoptedOrOverwritten() throws Exception {
        DataSource source=database(); JdbcTemplate jdbc=new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE existing_user_work(value TEXT)");
        jdbc.update("INSERT INTO existing_user_work VALUES ('preserved')");
        assertThrows(IllegalStateException.class,()->new SchemaMigrationRunner(source,true).migrate());
        assertEquals("preserved",jdbc.queryForObject("SELECT value FROM existing_user_work",String.class));
    }
    @Test void allConnectionsEnforceForeignKeys() throws Exception {
        DataSource source=database(); migrate(source);
        for (int index=0;index<2;index++) {
            try (Connection connection=source.getConnection(); Statement statement=connection.createStatement();
                 ResultSet rows=statement.executeQuery("PRAGMA foreign_keys")) {
                assertTrue(rows.next()); assertEquals(1,rows.getInt(1));
            }
        }
        assertThrows(org.springframework.dao.DataAccessException.class,()->new JdbcTemplate(source).update(
                "INSERT INTO customer_profiles(user_id,phone,address) VALUES (?,?,?)",UUID.randomUUID().toString(),"Synthetic","Synthetic"));
    }
    @Test void transactionRollsBackUserProfileAndAuditTogether() throws Exception {
        DataSource source=database(); JdbcTemplate jdbc=migrate(source);
        TransactionTemplate transaction=new TransactionTemplate(new DataSourceTransactionManager(source));
        String id=UUID.randomUUID().toString();
        assertThrows(IllegalStateException.class,()->transaction.executeWithoutResult(status->{
            insert(jdbc,id,"rollback@example.invalid");
            jdbc.update("INSERT INTO customer_profiles VALUES (?,?,?)",id,"Synthetic","Synthetic");
            jdbc.update("INSERT INTO audit_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),id,"ACCOUNT_CREATED",
                    "USER",id,"2026-12-10T00:00:00Z",UUID.randomUUID().toString(),"Synthetic test");
            throw new IllegalStateException("Synthetic failure after all three writes");
        }));
        for (String table:new String[]{"users","customer_profiles","audit_events"}) {
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));
        }
    }
    @Test void temporaryDatabasesAreIsolated() throws Exception {
        JdbcTemplate first=migrate(database()); JdbcTemplate second=migrate(database());
        insert(first,UUID.randomUUID().toString(),"isolated@example.invalid");
        assertEquals(1,first.queryForObject("SELECT COUNT(*) FROM users",Integer.class));
        assertEquals(0,second.queryForObject("SELECT COUNT(*) FROM users",Integer.class));
    }
    private void insert(JdbcTemplate jdbc,String id,String email) {
        jdbc.update("INSERT INTO users(id,email,display_name,password_hash,role,status,created_at) VALUES (?,?,?,?,?,?,?)",
                id,email,"Synthetic","not-a-real-hash-just-a-database-fixture","FARMER","PENDING","2026-12-10T00:00:00Z");
    }
}
