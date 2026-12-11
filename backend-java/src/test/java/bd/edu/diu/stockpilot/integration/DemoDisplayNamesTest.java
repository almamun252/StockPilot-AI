package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.StockPilotApplication;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoDisplayNames;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

final class DemoDisplayNamesTest {
    @Test void freshNamesAndSafeLegacyUpgradePreserveIdentityAndUserWork() throws Exception {
        Path parent=Path.of("target/test-databases");Files.createDirectories(parent);
        Path root=Files.createTempDirectory(parent,"presentation-").toAbsolutePath();
        Files.writeString(root.resolve("AGENTS.md"),"Isolated synthetic presentation fixture");Files.createDirectories(root.resolve("backend-java"));Files.writeString(root.resolve("backend-java/pom.xml"),"Synthetic marker");
        try(var context=new SpringApplication(StockPilotApplication.class).run("--spring.profiles.active=dev,demo,test","--stockpilot.demo.enabled=true","--stockpilot.demo.project-root="+root,"--stockpilot.database.path="+root.resolve("database/demo/stockpilot-demo.sqlite3"),"--stockpilot.database.target-version=10","--stockpilot.database.allow-create=true","--stockpilot.database.migrations-enabled=true","--stockpilot.bootstrap.enabled=true","--STOCKPILOT_AI_ENABLED=false","--STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED=false","--STOCKPILOT_CREDENTIAL_MASTER_KEY="+Base64.getEncoder().encodeToString(new byte[32]),"--server.port=0")) {
            var jdbc=context.getBean(JdbcTemplate.class);
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE name LIKE '%Demo%'",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE display_name LIKE '%Synthetic%'",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM warehouses WHERE name LIKE '%Fictional%'",Integer.class));
            String admin=jdbc.queryForObject("SELECT id FROM users WHERE email='admin@stockpilot.demo'",String.class);
            String rice=jdbc.queryForObject("SELECT id FROM products WHERE name='Rice'",String.class);
            String category=jdbc.queryForObject("SELECT category_id FROM products WHERE id=?",String.class,rice);
            String location=jdbc.queryForObject("SELECT id FROM personal_locations WHERE name='Farm Home Storeroom'",String.class);
            String day=jdbc.queryForObject("SELECT initialized_on FROM demo_seed",String.class);
            context.getBean(UserAISettingsService.class).save(admin,"synthetic-presentation-test-key");
            var accounts=jdbc.queryForList("SELECT id,email,password_hash,role,status,created_at,authentication_version FROM users ORDER BY id");
            var settings=jdbc.queryForList("SELECT * FROM user_ai_settings");
            var batches=jdbc.queryForList("SELECT * FROM storage_batches ORDER BY id");
            var stock=jdbc.queryForList("SELECT * FROM owned_inventory ORDER BY id");
            var sales=jdbc.queryForList("SELECT * FROM owned_sales ORDER BY id");
            var prices=jdbc.queryForList("SELECT * FROM market_observations ORDER BY id");
            // Simulate retained pre-polish seed names, then create a genuinely new matching-name record.
            jdbc.update("UPDATE products SET name='Rice (Demo)' WHERE id=?",rice);
            jdbc.update("UPDATE personal_locations SET name='Synthetic farm home storeroom' WHERE id=?",location);
            jdbc.update("UPDATE users SET display_name='Demo Administrator (Synthetic)' WHERE id=?",admin);
            String custom=context.getBean(CatalogService.class).saveProduct(admin,null,"Onion (Demo)",category,"SYNTHETIC: illustrative conditions, not agricultural safety guidance","KG",120,BigDecimal.ZERO,new BigDecimal("30"),false,Set.of(StorageType.GENERAL),true,UUID.randomUUID().toString()).getDomain().getId();
            jdbc.update("UPDATE products SET name='My Custom Potato' WHERE name='Potato'");
            var transactions=context.getBean(TransactionTemplate.class);
            transactions.executeWithoutResult(t->new DemoDisplayNames(jdbc,day).apply());
            assertEquals("Rice",jdbc.queryForObject("SELECT name FROM products WHERE id=?",String.class,rice));
            assertEquals("Farm Home Storeroom",jdbc.queryForObject("SELECT name FROM personal_locations WHERE id=?",String.class,location));
            assertEquals("Nadia Rahman",jdbc.queryForObject("SELECT display_name FROM users WHERE id=?",String.class,admin));
            assertEquals("Onion (Demo)",jdbc.queryForObject("SELECT name FROM products WHERE id=?",String.class,custom));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE name='My Custom Potato'",Integer.class));
            assertEquals(accounts,jdbc.queryForList("SELECT id,email,password_hash,role,status,created_at,authentication_version FROM users ORDER BY id"));assertEquals(settings,jdbc.queryForList("SELECT * FROM user_ai_settings"));assertEquals(batches,jdbc.queryForList("SELECT * FROM storage_batches ORDER BY id"));assertEquals(stock,jdbc.queryForList("SELECT * FROM owned_inventory ORDER BY id"));assertEquals(sales,jdbc.queryForList("SELECT * FROM owned_sales ORDER BY id"));assertEquals(prices,jdbc.queryForList("SELECT * FROM market_observations ORDER BY id"));
            int changes=jdbc.queryForObject("SELECT COUNT(*) FROM demo_display_name_changes",Integer.class);
            transactions.executeWithoutResult(t->new DemoDisplayNames(jdbc,day).apply());assertEquals(changes,jdbc.queryForObject("SELECT COUNT(*) FROM demo_display_name_changes",Integer.class));assertTrue(jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
        }
    }
}
