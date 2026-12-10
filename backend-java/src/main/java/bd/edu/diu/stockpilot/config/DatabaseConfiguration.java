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
    @Bean public Clock accountClock() { return Clock.tickSeconds(java.time.ZoneOffset.UTC); }
    @Bean public UserFactory userFactory() { return new UserFactory(); }
    @Bean public DataSource dataSource(Environment environment) throws java.io.IOException {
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
    @Bean public UserRepository userRepository(JdbcTemplate jdbc,UserFactory factory) { return new JdbcUserRepository(jdbc,factory); }
}

