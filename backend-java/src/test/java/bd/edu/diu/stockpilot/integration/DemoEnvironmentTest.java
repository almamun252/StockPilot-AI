package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.StockPilotApplication;
import bd.edu.diu.stockpilot.infrastructure.demo.*;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.application.advisor.MarketAdvisorService;
import bd.edu.diu.stockpilot.api.dto.AdvisorRequest;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.*;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.nio.file.*;
import java.net.*;
import java.net.http.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Focused, isolated demo acceptance; normal development records and credentials are never used. */
class DemoEnvironmentTest {
    private Path root() throws Exception {
        Path parent=Path.of("target/test-databases");Files.createDirectories(parent);Path root=Files.createTempDirectory(parent,"demo-").toAbsolutePath();
        Files.writeString(root.resolve("AGENTS.md"),"Synthetic isolated test root");Files.createDirectories(root.resolve("backend-java"));Files.writeString(root.resolve("backend-java/pom.xml"),"Synthetic marker");return root;
    }
    private String[] args(Path root){return new String[]{"--spring.profiles.active=dev,demo,test","--stockpilot.demo.enabled=true","--stockpilot.demo.project-root="+root,"--stockpilot.database.path="+root.resolve("database/demo/stockpilot-demo.sqlite3"),"--stockpilot.database.target-version=9","--stockpilot.database.allow-create=true","--stockpilot.database.migrations-enabled=true","--stockpilot.bootstrap.enabled=true","--STOCKPILOT_AI_ENABLED=false","--STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED=false","--STOCKPILOT_CREDENTIAL_MASTER_KEY="+Base64.getEncoder().encodeToString(new byte[32]),"--server.port=0"};}
    private ConfigurableApplicationContext start(Path root){return new SpringApplication(StockPilotApplication.class).run(args(root));}
    @Test void disabledModeAndUnsafeTargetsAreRejected() throws Exception {
        DemoClock replay=new DemoClock();java.time.Instant fixed=java.time.Instant.parse("2026-01-01T00:00:00Z");try(var scope=replay.at(fixed)){assertEquals(fixed,replay.withZone(java.time.ZoneId.of("Asia/Dhaka")).instant());}
        Path root=root();StandardEnvironment env=new StandardEnvironment();env.setActiveProfiles("demo");
        env.getPropertySources().addFirst(new MapPropertySource("test",new HashMap<>(Map.of("stockpilot.demo.enabled","false"))));assertFalse(new DemoEnvironment(env).enabled());
        Map<String,Object> values=new HashMap<>(Map.of("stockpilot.demo.enabled","true","stockpilot.demo.project-root",root.toString(),"stockpilot.database.path",root.resolve("database/development/accounts.sqlite3").toString()));env.getPropertySources().addFirst(new MapPropertySource("guard",values));
        assertThrows(IllegalStateException.class,()->new DemoEnvironment(env));values.put("stockpilot.database.path",root.resolve("database/demo/stockpilot-demo.sqlite3").toString());assertTrue(new DemoEnvironment(env).enabled());
        env.setActiveProfiles("demo","prod");assertThrows(IllegalStateException.class,()->new DemoEnvironment(env));
        values.put("server.address","0.0.0.0");env.setActiveProfiles("demo");assertThrows(IllegalStateException.class,()->new DemoEnvironment(env));
    }
    @Test void coherentSeedRealAuthenticationRestartAndSafeReset() throws Exception {
        Path root=root();Path database=root.resolve("database/demo/stockpilot-demo.sqlite3");String retainedHash;String admin;Map<String,Object> counts;
        try(var context=start(root)){
            var jdbc=context.getBean(JdbcTemplate.class);var users=context.getBean(UserRepository.class);var initializer=context.getBean(DemoDataInitializer.class);
            counts=(Map<String,Object>)initializer.status().get("counts");assertEquals(21,counts.get("users"));assertEquals(40,counts.get("storage_requests"));assertEquals(30,counts.get("storage_batches"));assertEquals(1440,counts.get("market_observations"));assertEquals(50,counts.get("quality_inspections"));assertEquals(30,counts.get("sales_transactions"));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM market_observations WHERE provenance!='SIMULATED' OR verified!=0",Integer.class));
            assertEquals(23500000L,jdbc.queryForObject("SELECT SUM(remaining_grams) FROM storage_batches",Long.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM storage_units u WHERE u.capacity_grams < (SELECT COALESCE(SUM(b.remaining_grams),0) FROM storage_batches b WHERE b.storage_unit_id=u.id)",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM sales_transactions s LEFT JOIN stock_releases r ON r.id=s.release_id WHERE r.id IS NULL",Integer.class));
            assertTrue(jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
            String[] roles={"SYSTEM_ADMIN","WAREHOUSE_MANAGER","WAREHOUSE_STAFF","FARMER","TRADER"};
            for(int i=0;i<5;i++){Client client=new Client(context);var response=client.login(DemoDataInitializer.EMAILS.get(i));assertEquals(200,response.statusCode());assertEquals(roles[i],context.getBean(JsonMapper.class).readTree(response.body()).get("role").asText());if(i>0){assertEquals(403,client.get("/users").statusCode());}if(i>=3){assertEquals(200,client.get("/financial-summary").statusCode());var summary=context.getBean(JsonMapper.class).readTree(client.get("/sales-summary").body());assertTrue(new BigDecimal(summary.get("revenueBdt").asText()).signum()>0);assertEquals("COMPLETE_RECORDED_COSTS",summary.get("costCompleteness").asText());}}
            var scenarios=(List<Map<String,Object>>)initializer.status().get("scenarios");
            for(String email:List.of("farmer@stockpilot.demo","trader@stockpilot.demo")){
                var selected=scenarios.stream().filter(row->row.get("ownerEmail").equals(email)).findFirst().orElseThrow();String actor=users.findByEmail(email).orElseThrow().getUser().getId();
                var body=new AdvisorRequest();body.setForecastIds(List.of(selected.get("forecastId").toString()));body.setTransportBdt(BigDecimal.ZERO);body.setHandlingBdt(BigDecimal.ZERO);body.setOtherCostBdt(BigDecimal.ZERO);
                var result=context.getBean(MarketAdvisorService.class).generate(actor,selected.get("batchId").toString(),body,UUID.randomUUID().toString());assertEquals("LOCAL_RULE_BASED",result.get("origin"));assertTrue(Set.of("HOLD","SELL_NOW").contains(result.get("action")),result.toString());assertEquals(true,result.get("isCurrent"));
            }
            admin=users.findByEmail("admin@stockpilot.demo").orElseThrow().getUser().getId();retainedHash=users.findById(admin).orElseThrow().getPasswordHash();
            context.getBean(CatalogService.class).saveCategory(admin,null,"Synthetic retained edit",null,true,UUID.randomUUID().toString());
            context.getBean(bd.edu.diu.stockpilot.application.advisor.UserAISettingsService.class).save(admin,"synthetic-demo-test-key-not-real");
            List<String> reset=new ArrayList<>(Arrays.asList(args(root)));reset.add("--stockpilot.command=reset-demo");reset.add("--stockpilot.demo.reset-confirmed=true");assertThrows(IllegalStateException.class,()->DemoResetCommand.run(reset.toArray(String[]::new)));
        }
        try(var context=start(root)){
            var jdbc=context.getBean(JdbcTemplate.class);assertEquals(21,jdbc.queryForObject("SELECT COUNT(*) FROM users",Integer.class));assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM product_categories WHERE name='Synthetic retained edit'",Integer.class));assertEquals(retainedHash,context.getBean(UserRepository.class).findById(admin).orElseThrow().getPasswordHash());assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed",Integer.class));
        }
        StandardEnvironment normal=new StandardEnvironment();normal.setActiveProfiles("prod");normal.getPropertySources().addFirst(new MapPropertySource("normal",Map.of("stockpilot.database.path",database.toString())));
        assertThrows(IllegalStateException.class,()->new bd.edu.diu.stockpilot.config.DatabaseConfiguration().dataSource(normal));
        byte[] before=Files.readAllBytes(database);List<String> reset=new ArrayList<>(Arrays.asList(args(root)));reset.add("--stockpilot.command=reset-demo");
        assertThrows(IllegalStateException.class,()->DemoResetCommand.run(reset.toArray(String[]::new)));assertArrayEquals(before,Files.readAllBytes(database));
        reset.add("--stockpilot.demo.reset-confirmed=true");List<String> failed=new ArrayList<>(reset);failed.add("--STOCKPILOT_AI_TIMEOUT_SECONDS=0");assertThrows(Exception.class,()->DemoResetCommand.run(failed.toArray(String[]::new)));assertArrayEquals(before,Files.readAllBytes(database));
        DemoResetCommand.run(reset.toArray(String[]::new));
        try(var context=start(root)){
            var jdbc=context.getBean(JdbcTemplate.class);assertEquals(counts,context.getBean(DemoDataInitializer.class).status().get("counts"));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM product_categories WHERE name='Synthetic retained edit'",Integer.class));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM user_ai_settings",Integer.class));assertEquals(72,jdbc.queryForObject("SELECT COUNT(*) FROM market_forecasts",Integer.class));assertTrue(jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
        }
    }
    private static final class Client {
        private final HttpClient http=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();private final String base;private final JsonMapper json;
        Client(ConfigurableApplicationContext context){base="http://127.0.0.1:"+context.getEnvironment().getProperty("local.server.port")+"/api/v1";json=context.getBean(JsonMapper.class);}
        HttpResponse<String> get(String path) throws Exception {return http.send(HttpRequest.newBuilder(URI.create(base+path)).GET().build(),HttpResponse.BodyHandlers.ofString());}
        HttpResponse<String> login(String email) throws Exception {String token=json.readTree(get("/auth/csrf").body()).get("token").asText();return http.send(HttpRequest.newBuilder(URI.create(base+"/auth/login")).header("Content-Type","application/json").header("X-CSRF-TOKEN",token).POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("email",email,"password",DemoDataInitializer.PASSWORD)))).build(),HttpResponse.BodyHandlers.ofString());}
    }
}
