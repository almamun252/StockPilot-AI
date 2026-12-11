package bd.edu.diu.stockpilot.config;

import bd.edu.diu.stockpilot.application.account.UserFactory;
import bd.edu.diu.stockpilot.infrastructure.persistence.*;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.sqlite.*;
import javax.sql.DataSource;
import java.nio.file.*;
import java.time.Clock;

@Configuration
public class DatabaseConfiguration {
    @Bean public Clock accountClock(bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment demo) { return demo.enabled()?new bd.edu.diu.stockpilot.infrastructure.demo.DemoClock():Clock.tickSeconds(java.time.ZoneOffset.UTC); }
    @Bean public UserFactory userFactory() { return new UserFactory(); }
    // Preserve the original non-Spring factory used by existing persistence tests.
    public DataSource dataSource(Environment environment) throws java.io.IOException {
        var demo=new bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment(environment);
        if(demo.enabled()){throw new IllegalStateException("Demo connections require the managed lifetime lease");}
        return dataSource(environment,demo,null);
    }
    @Bean public DataSource dataSource(Environment environment,bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment demo,bd.edu.diu.stockpilot.infrastructure.demo.DemoDatabaseLease lease) throws java.io.IOException {
        String configured=environment.getProperty("stockpilot.database.path","");
        if (configured.isBlank()) { throw new IllegalStateException("Set an explicit STOCKPILOT_DATABASE_PATH; no production DB is created by default"); }
        Path file=Path.of(configured).normalize();
        if (!file.isAbsolute()) { throw new IllegalStateException("Database path must be absolute"); }
        boolean create=environment.getProperty("stockpilot.database.allow-create",Boolean.class,false);
        if (Files.exists(file) && !Files.isRegularFile(file)) { throw new IllegalStateException("Database path must be a regular file"); }
        if (!Files.exists(file)) {
            if (!create) { throw new IllegalStateException("Database does not exist; explicit creation is disabled"); }
            Files.createDirectories(file.getParent());
        }
        // A copied/renamed demo database must never activate its public credentials in normal mode.
        if(!demo.enabled() && Files.exists(file) && Files.size(file)>0) {
            try(var connection=java.sql.DriverManager.getConnection("jdbc:sqlite:"+file);
                var statement=connection.prepareStatement("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='demo_seed'");
                var result=statement.executeQuery()) {
                if(result.next() && result.getInt(1)>0){throw new IllegalStateException("Demo database requires explicit isolated local demo mode");}
            } catch(java.sql.SQLException error){throw new IllegalStateException("Cannot verify database environment",error);}
        }
        SQLiteConfig config=new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        SQLiteDataSource source=new SQLiteDataSource(config);
        source.setUrl("jdbc:sqlite:"+file);
        return source;
    }
    @Bean(initMethod="migrate") public SchemaMigrationRunner migrations(DataSource source,Environment environment) {
        int target=environment.matchesProfiles("test")
                ? environment.getProperty("stockpilot.database.target-version",Integer.class,SchemaMigrationRunner.CURRENT_VERSION)
                : SchemaMigrationRunner.CURRENT_VERSION;
        return new SchemaMigrationRunner(source,environment.getProperty("stockpilot.database.migrations-enabled",Boolean.class,false),target);
    }
    @Bean public JdbcTemplate jdbcTemplate(DataSource source,SchemaMigrationRunner migrations) {
        JdbcTemplate jdbc=new JdbcTemplate(source);
        jdbc.setExceptionTranslator((task,sql,error) -> {
            if (error instanceof SQLiteException sqlite) {
                int code=sqlite.getResultCode().code;
                if (code==2067 || code==1555) { return new org.springframework.dao.DuplicateKeyException("Unique account constraint violated",error); }
                if ((code & 255)==19) { return new org.springframework.dao.DataIntegrityViolationException("Database constraint violated",error); }
                if ((code & 255)==5 || (code & 255)==6) { return new org.springframework.dao.CannotAcquireLockException("Database is busy",error); }
            }
            return null;
        });
        return jdbc;
    }
    @Bean public TransactionTemplate accountTransactions(DataSource source) {
        return new TransactionTemplate(new DataSourceTransactionManager(source));
    }
    @Bean public bd.edu.diu.stockpilot.repository.WorkspaceLookup workspaceLookup(JdbcTemplate jdbc) { return new JdbcWorkspaceLookup(jdbc); }
    @Bean public UserRepository userRepository(JdbcTemplate jdbc,UserFactory factory) { return new JdbcUserRepository(jdbc,factory); }
}

