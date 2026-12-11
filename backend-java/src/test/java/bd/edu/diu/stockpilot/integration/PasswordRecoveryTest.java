package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.StockPilotApplication;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.bootstrap.*;
import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic credentials and isolated SQLite files only; never the owner's development database. */
class PasswordRecoveryTest {
    private String password(int length) {
        return UUID.randomUUID().toString().replace("-", "").repeat(5).substring(0, length);
    }
    @Test void demoAndProductionBoundaries() {
        var demo = new PasswordPolicy(true);
        var production = new PasswordPolicy(false);
        assertDoesNotThrow(() -> demo.validate(password(6)));
        assertDoesNotThrow(() -> demo.validate(password(128)));
        assertThrows(AccountException.class, () -> demo.validate(password(5)));
        assertThrows(AccountException.class, () -> demo.validate(password(129)));
        assertThrows(AccountException.class, () -> demo.validate("      "));
        assertThrows(AccountException.class, () -> production.validate(password(11)));
        assertDoesNotThrow(() -> production.validate(password(12)));
        assertDoesNotThrow(() -> production.validate(password(128)));
        assertThrows(AccountException.class, () -> production.validate(password(129)));
    }
    @Test void demoHttpRegistrationCreationChangeAndLoginUseSixCharacterPolicy() throws Exception {
        try (var f = new Fixture("dev", "test")) {
            String initial = password(6), changed = password(6);
            String admin = f.accounts.bootstrapAdministrator("demo@example.invalid", initial, "Synthetic admin").getId();
            var client = f.client();
            assertEquals(6, f.json.readTree(client.get("/auth/password-policy").body()).get("minimumLength").asInt());
            assertEquals(200, client.login("demo@example.invalid", initial).statusCode());
            assertEquals(400, client.post("/auth/register", f.registration(password(5))).statusCode());
            assertEquals(400, client.post("/auth/register", f.registration(password(129))).statusCode());
            assertEquals(201, client.post("/auth/register", f.registration(password(6))).statusCode());
            assertEquals(201, client.post("/users", Map.of("email", "staff@example.invalid", "password", password(6), "displayName", "Synthetic staff", "role", "WAREHOUSE_STAFF")).statusCode());
            assertEquals(204, client.post("/auth/password", Map.of("currentPassword", initial, "newPassword", changed)).statusCode());
            assertEquals(200, f.client().login("demo@example.invalid", changed).statusCode());
            assertEquals(1, f.users.findById(admin).orElseThrow().getAuthenticationVersion());
        }
    }
    @Test void productionWinsOverDevAndLoginAcceptsAnExistingShortHash() throws Exception {
        try (var f = new Fixture("dev", "prod", "test")) {
            assertEquals(12, f.context.getBean(PasswordPolicy.class).minimumLength());
            assertThrows(AccountException.class, () -> f.accounts.bootstrapAdministrator("admin@example.invalid", password(6), "Synthetic"));
            String original = password(12);
            String admin = f.accounts.bootstrapAdministrator("admin@example.invalid", original, "Synthetic admin").getId();
            var client = f.client();
            assertEquals(12, f.json.readTree(client.get("/auth/password-policy").body()).get("minimumLength").asInt());
            assertEquals(200, client.login("admin@example.invalid", original).statusCode());
            assertEquals(400, client.post("/auth/register", f.registration(password(6))).statusCode());
            assertEquals(201, client.post("/auth/register", f.registration(password(12))).statusCode());
            assertEquals(400, client.post("/users", Map.of("email", "staff@example.invalid", "password", password(11), "displayName", "Synthetic", "role", "WAREHOUSE_STAFF")).statusCode());
            assertEquals(400, client.post("/auth/password", Map.of("currentPassword", original, "newPassword", password(6))).statusCode());
            assertThrows(AccountException.class, () -> f.context.getBean(LocalAdministratorRecovery.class).reset("admin@example.invalid", password(12)));
            // A previously accepted hash remains usable after the new-password policy changes.
            String legacy = password(6);
            assertTrue(f.users.updatePassword(admin, f.encoder.encode(legacy), 0));
            assertEquals(200, f.client().login("admin@example.invalid", legacy).statusCode());
        }
    }
    @Test void localResetPreservesOtherRecordsRevokesSelectedSessionsAndChecksConfirmation() throws Exception {
        try (var f = new Fixture("dev", "test")) {
            String original = password(6), replacement = password(6), otherPassword = password(6);
            String admin = f.accounts.bootstrapAdministrator("admin@example.invalid", original, "Synthetic admin").getId();
            String other = f.accounts.createPrivileged(admin, "manager@example.invalid", otherPassword, "Synthetic manager", Role.WAREHOUSE_MANAGER).getId();
            var administrator = f.client(); var manager = f.client();
            assertEquals(200, administrator.login("admin@example.invalid", original).statusCode());
            assertEquals(200, manager.login("manager@example.invalid", otherPassword).statusCode());
            String otherHash = f.users.findById(other).orElseThrow().getPasswordHash();
            var recovery = f.context.getBean(LocalAdministratorRecovery.class);
            long audits = f.jdbc.queryForObject("SELECT COUNT(*) FROM audit_events", Long.class);
            assertThrows(AccountException.class, () -> recovery.reset("manager@example.invalid", replacement));
            assertThrows(AccountException.class, () -> recovery.reset("missing@example.invalid", replacement));
            assertThrows(AccountException.class, () -> recovery.reset("admin@example.invalid", password(5)));
            assertThrows(AccountException.class, () -> f.withInput("admin@example.invalid\n" + replacement + "\nwrong-confirmation\n", () -> AdministratorPasswordReset.run(f.context)));
            assertEquals(audits, f.jdbc.queryForObject("SELECT COUNT(*) FROM audit_events", Long.class));
            String output = f.withInput("admin@example.invalid\n" + replacement + "\n" + replacement + "\n", () -> AdministratorPasswordReset.run(f.context));
            assertTrue(output.contains("SUCCESS")); assertFalse(output.contains(replacement));
            assertEquals(1, f.users.findById(admin).orElseThrow().getAuthenticationVersion());
            assertEquals(otherHash, f.users.findById(other).orElseThrow().getPasswordHash());
            assertEquals(2, f.jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class));
            assertEquals(audits + 1, f.jdbc.queryForObject("SELECT COUNT(*) FROM audit_events", Long.class));
            assertEquals(401, administrator.get("/auth/me").statusCode());
            assertEquals(200, manager.get("/auth/me").statusCode());
            assertEquals(401, f.client().login("admin@example.invalid", original).statusCode());
            assertEquals(200, f.client().login("admin@example.invalid", replacement).statusCode());
            assertTrue(f.jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
        }
    }
    @Test void initializedDatabaseWithoutAdministratorRetriesBootstrapInSameProcess() throws Exception {
        try (var f = new Fixture("dev", "test")) {
            assertTrue(Files.exists(f.database)); assertEquals(0, f.users.countAdministrators());
            String valid = password(6), invalid = password(5);
            String output = f.withInput("admin@example.invalid\nSynthetic admin\n" + invalid + "\nadmin@example.invalid\nSynthetic admin\n" + valid + "\n", () -> AdministratorBootstrap.run(f.context));
            assertTrue(output.contains("Try again")); assertTrue(output.contains("Administrator created"));
            assertFalse(output.contains(valid)); assertFalse(output.contains(invalid));
            assertTrue(f.context.isActive()); assertEquals(1, f.users.countAdministrators());
            assertEquals(200, f.client().login("admin@example.invalid", valid).statusCode());
        }
    }
    @FunctionalInterface private interface InputOperation { void run() throws Exception; }
    private static final class Fixture implements AutoCloseable {
        final ConfigurableApplicationContext context;
        final Path database;
        final AccountService accounts;
        final UserRepository users;
        final PasswordEncoder encoder;
        final JdbcTemplate jdbc;
        final JsonMapper json;
        final String base;
        Fixture(String... profiles) throws Exception {
            Path directory = Path.of("target/test-databases"); Files.createDirectories(directory);
            database = Files.createTempDirectory(directory, "password-").resolve("accounts.sqlite3").toAbsolutePath();
            var application = new SpringApplication(StockPilotApplication.class);
            application.setAdditionalProfiles(profiles);
            context = application.run("--stockpilot.database.path=" + database, "--stockpilot.database.target-version=9", "--server.port=0",
                    "--stockpilot.bootstrap.enabled=true", "--stockpilot.bootstrap.stdin=true", "--stockpilot.recovery.stdin=true",
                    "--stockpilot.command=reset-admin", "--stockpilot.recovery.enabled=true");
            accounts = context.getBean(AccountService.class); users = context.getBean(UserRepository.class);
            encoder = context.getBean(PasswordEncoder.class); jdbc = context.getBean(JdbcTemplate.class); json = context.getBean(JsonMapper.class);
            base = "http://127.0.0.1:" + context.getEnvironment().getProperty("local.server.port") + "/api/v1";
        }
        Map<String, Object> registration(String password) {
            return Map.of("email", UUID.randomUUID() + "@example.invalid", "password", password, "displayName", "Synthetic customer", "role", "FARMER", "phone", "Synthetic", "address", "Synthetic");
        }
        String withInput(String input, InputOperation operation) throws Exception {
            InputStream beforeInput = System.in; PrintStream beforeOutput = System.out;
            var output = new ByteArrayOutputStream();
            try {
                System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
                System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
                operation.run(); return output.toString(StandardCharsets.UTF_8);
            } finally { System.setIn(beforeInput); System.setOut(beforeOutput); }
        }
        Client client() { return new Client(); }
        final class Client {
            final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
            String token;
            HttpResponse<String> get(String path) throws Exception {
                return http.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
            }
            void csrf() throws Exception { token = json.readTree(get("/auth/csrf").body()).get("token").asText(); }
            HttpResponse<String> post(String path, Object body) throws Exception {
                if (token == null) { csrf(); }
                return http.send(HttpRequest.newBuilder(URI.create(base + path)).header("Content-Type", "application/json").header("X-CSRF-TOKEN", token)
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
            }
            HttpResponse<String> login(String email, String password) throws Exception {
                csrf(); var response = post("/auth/login", Map.of("email", email, "password", password));
                if (response.statusCode() == 200) { csrf(); } return response;
            }
        }
        public void close() { context.close(); }
    }
}
