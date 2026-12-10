package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.StockPilotApplication;
import bd.edu.diu.stockpilot.application.account.AccountService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/** JUnit 5 owns lifecycle; no Spring/JUnit 6 extension or mocked HTTP security. */
final class HttpTestServer implements AutoCloseable {
    static final String TEST_PASSWORD="Synthetic-test-pass!2026";
    final ConfigurableApplicationContext context;
    final JsonMapper json;
    final String base;
    final Path database;
    final String adminId;
    HttpTestServer(String... overrides) throws IOException {
        Path directory=Path.of("target/test-databases");
        Files.createDirectories(directory);
        database=Files.createTempDirectory(directory,"http-").resolve("accounts.sqlite3").toAbsolutePath();
        SpringApplication application=new SpringApplication(StockPilotApplication.class);
        application.setAdditionalProfiles("test");
        application.addInitializers(applicationContext -> {
            List<String> properties=new ArrayList<>(List.of("stockpilot.database.path="+database,
                    "stockpilot.bootstrap.enabled=true","server.port=0"));
            properties.addAll(Arrays.asList(overrides));
            TestPropertyValues.of(properties.toArray(String[]::new)).applyTo(applicationContext);
        });
        context=application.run();
        Integer port=context.getEnvironment().getProperty("local.server.port",Integer.class);
        if (port==null) { throw new IllegalStateException("Embedded server did not publish its port"); }
        base="http://127.0.0.1:"+port+"/api/v1";
        json=context.getBean(JsonMapper.class);
        adminId=context.getBean(AccountService.class).bootstrapAdministrator("admin@example.invalid",TEST_PASSWORD,"Synthetic administrator").getId();
    }
    Client client() { return new Client(); }
    @Override public void close() { context.close(); }

    final class Client {
        final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        final HttpClient http=HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).build();
        String csrf;
        String header="X-CSRF-TOKEN";
        HttpResponse<String> request(String method,String path,Object body,boolean token,String origin,String key) throws Exception {
            HttpRequest.Builder builder=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(15)).header("Accept","application/json");
            if (token && csrf!=null) { builder.header(header,csrf); }
            if (origin!=null) { builder.header("Origin",origin); }
            if (key!=null) { builder.header("Idempotency-Key",key); }
            if (body!=null) {
                builder.header("Content-Type","application/json");
                builder.method(method,HttpRequest.BodyPublishers.ofString(body instanceof String value ? value : json.writeValueAsString(body)));
            } else { builder.method(method,HttpRequest.BodyPublishers.noBody()); }
            return http.send(builder.build(),HttpResponse.BodyHandlers.ofString());
        }
        HttpResponse<String> get(String path) throws Exception { return request("GET",path,null,false,null,null); }
        HttpResponse<String> mutate(String method,String path,Object body) throws Exception {
            return request(method,path,body,true,null,UUID.randomUUID().toString());
        }
        void csrf() throws Exception {
            HttpResponse<String> response=get("/auth/csrf");
            if (response.statusCode()!=200) { throw new IllegalStateException("CSRF setup failed: "+response.statusCode()+" "+response.body()); }
            var node=json.readTree(response.body());
            csrf=node.get("token").asText(); header=node.get("headerName").asText();
        }
        HttpResponse<String> login(String email,String password) throws Exception {
            csrf();
            HttpResponse<String> response=mutate("POST","/auth/login",Map.of("email",email,"password",password));
            if (response.statusCode()==200) { csrf(); }
            return response;
        }
        String sessionId() {
            for (HttpCookie cookie:cookies.getCookieStore().getCookies()) {
                if ("STOCKPILOT_SESSION".equals(cookie.getName())) { return cookie.getValue(); }
            }
            return null;
        }
    }
}

