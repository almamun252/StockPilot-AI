package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.net.http.HttpResponse;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static bd.edu.diu.stockpilot.integration.HttpTestServer.TEST_PASSWORD;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccountHttpIntegrationTest {
    private HttpTestServer server;
    private HttpTestServer.Client admin;
    @BeforeAll void start() throws Exception {
        server=new HttpTestServer();
        admin=server.client();
        assertEquals(200,admin.login("admin@example.invalid",TEST_PASSWORD).statusCode());
    }
    @AfterAll void stop() { if (server!=null) { server.close(); } }
    private Map<String,Object> registration(String role,String email) {
        return Map.of("email",email,"password",TEST_PASSWORD,"displayName","Synthetic customer",
                "role",role,"phone","SYNTHETIC","address","Synthetic Bangladesh");
    }
    private String email() { return "test-"+UUID.randomUUID()+"@example.invalid"; }
    private String register(String role,String email) throws Exception {
        HttpTestServer.Client client=server.client(); client.csrf();
        HttpResponse<String> response=client.mutate("POST","/auth/register",registration(role,email));
        assertEquals(201,response.statusCode(),response.body());
        return server.json.readTree(response.body()).get("id").asText();
    }
    private String active(String role,String email) throws Exception {
        String id=register(role,email);
        HttpResponse<String> response=admin.mutate("POST","/users/"+id+"/status",Map.of("status","ACTIVE","reason","Synthetic test activation"));
        assertEquals(200,response.statusCode(),response.body()); return id;
    }
    private HttpTestServer.Client customer(String role) throws Exception {
        String email=email(); active(role,email);
        HttpTestServer.Client client=server.client();
        assertEquals(200,client.login(email,TEST_PASSWORD).statusCode()); return client;
    }
    @Test void healthIsPublicAndDoesNotExposeDatabaseDetails() throws Exception {
        HttpResponse<String> response=server.client().get("/health");
        assertEquals(200,response.statusCode());
        assertEquals("UP",server.json.readTree(response.body()).get("status").asText());
        assertFalse(response.body().contains("sqlite"));
    }
    @Test void farmerRegistrationIsPendingAndHasCorrectPersistedSubtype() throws Exception {
        String email=email(); String id=register("FARMER",email);
        StoredAccount stored=server.context.getBean(UserRepository.class).findById(id).orElseThrow();
        assertInstanceOf(Farmer.class,stored.getUser());
        assertEquals(AccountStatus.PENDING,stored.getUser().getStatus());
    }
    @Test void traderRegistrationHasCustomerProfileAndCorrectSubtype() throws Exception {
        String id=register("TRADER",email());
        User user=server.context.getBean(UserRepository.class).findById(id).orElseThrow().getUser();
        assertInstanceOf(Trader.class,user);
        assertEquals("SYNTHETIC",((Customer)user).getPhone());
    }
    @Test void passwordsAreSaltedArgon2idAndNeverReturned() throws Exception {
        String email=email(); String id=register("FARMER",email);
        StoredAccount account=server.context.getBean(UserRepository.class).findById(id).orElseThrow();
        assertTrue(account.getPasswordHash().startsWith("$argon2id$"));
        assertNotEquals(TEST_PASSWORD,account.getPasswordHash());
        assertTrue(server.context.getBean(PasswordEncoder.class).matches(TEST_PASSWORD,account.getPasswordHash()));
        String other=register("FARMER",email());
        assertNotEquals(account.getPasswordHash(),server.context.getBean(UserRepository.class).findById(other).orElseThrow().getPasswordHash());
        String response=admin.get("/users/"+id).body().toLowerCase(Locale.ROOT);
        assertFalse(response.contains("password")); assertFalse(response.contains("hash")); assertFalse(response.contains("authenticationversion"));
    }
    @Test void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        String email=email(); register("FARMER",email);
        HttpTestServer.Client client=server.client(); client.csrf();
        assertEquals(409,client.mutate("POST","/auth/register",registration("FARMER",email.toUpperCase(Locale.ROOT))).statusCode());
    }
    @Test void invalidRegistrationReturnsSafeFieldErrors() throws Exception {
        HttpTestServer.Client client=server.client(); client.csrf();
        HttpResponse<String> response=client.mutate("POST","/auth/register",Map.of("email","bad","password","short","displayName","","role","FARMER","phone","","address",""));
        assertEquals(400,response.statusCode());
        assertEquals("VALIDATION_FAILED",server.json.readTree(response.body()).get("code").asText());
        assertFalse(response.body().contains("short")); assertFalse(response.body().contains("stackTrace"));
        assertNotNull(server.json.readTree(response.body()).get("correlationId"));
    }
    @Test void allPrivilegedPublicRegistrationRolesAreRejected() throws Exception {
        for (String role:List.of("SYSTEM_ADMIN","WAREHOUSE_MANAGER","WAREHOUSE_STAFF")) {
            HttpTestServer.Client client=server.client(); client.csrf();
            assertEquals(403,client.mutate("POST","/auth/register",registration(role,email())).statusCode());
        }
    }
    @Test void pendingAccountCannotLoginAndFailureIsGeneric() throws Exception {
        String email=email(); register("FARMER",email);
        HttpResponse<String> response=server.client().login(email,TEST_PASSWORD);
        assertEquals(401,response.statusCode());
        assertEquals("Authentication failed",server.json.readTree(response.body()).get("message").asText());
    }
    @Test void invalidAndUnknownCredentialsHaveSameResponse() throws Exception {
        HttpResponse<String> unknown=server.client().login(email(),TEST_PASSWORD);
        HttpResponse<String> wrong=server.client().login("admin@example.invalid","Wrong-test-password");
        assertEquals(401,unknown.statusCode()); assertEquals(401,wrong.statusCode());
        assertEquals(server.json.readTree(unknown.body()).get("message"),server.json.readTree(wrong.body()).get("message"));
        assertEquals(server.json.readTree(unknown.body()).get("code"),server.json.readTree(wrong.body()).get("code"));
    }
    @Test void activeFarmerAndTraderCanReadOnlyTheirOwnProfile() throws Exception {
        for (String role:List.of("FARMER","TRADER")) {
            String email=email(); String id=active(role,email);
            HttpTestServer.Client client=server.client(); assertEquals(200,client.login(email,TEST_PASSWORD).statusCode());
            HttpResponse<String> own=client.get("/me");
            assertEquals(200,own.statusCode()); assertEquals(id,server.json.readTree(own.body()).get("id").asText());
            assertEquals(role,server.json.readTree(own.body()).get("role").asText());
            assertEquals(200,client.get("/auth/me").statusCode());
            assertEquals(403,client.get("/users/"+server.adminId).statusCode());
        }
    }
    @Test void profileUpdateUsesServerIdentityAndPreservesProtectedFields() throws Exception {
        HttpTestServer.Client client=customer("FARMER");
        var before=server.json.readTree(client.get("/me").body());
        HttpResponse<String> response=client.mutate("PATCH","/me",Map.of("displayName","Updated synthetic name","phone","UPDATED","address","Updated synthetic address"));
        assertEquals(200,response.statusCode(),response.body());
        var after=server.json.readTree(response.body());
        assertEquals(before.get("id"),after.get("id")); assertEquals(before.get("role"),after.get("role"));
        assertEquals(before.get("email"),after.get("email")); assertEquals(before.get("status"),after.get("status"));
        assertEquals("UPDATED",after.get("phone").asText());
    }
    @Test void protectedProfileFieldsAreRejectedRatherThanSilentlyIgnored() throws Exception {
        HttpTestServer.Client client=customer("TRADER");
        for (String field:List.of("role","id","status","email","passwordHash","authenticationVersion")) {
            assertEquals(400,client.mutate("PATCH","/me",Map.of(field,"SYSTEM_ADMIN")).statusCode(),field);
        }
        assertEquals("TRADER",server.json.readTree(client.get("/me").body()).get("role").asText());
    }
    @Test void unauthenticatedRequestsCannotReadPrivateProfilesOrAdminUsers() throws Exception {
        HttpTestServer.Client client=server.client();
        assertEquals(401,client.get("/me").statusCode());
        assertEquals(401,client.get("/users").statusCode());
    }
    @Test void farmerCannotCreateStaffOrManageAnotherUsersStatus() throws Exception {
        HttpTestServer.Client client=customer("FARMER");
        assertEquals(403,client.mutate("POST","/users",Map.of("email",email(),"password",TEST_PASSWORD,"displayName","Unauthorized","role","WAREHOUSE_STAFF")).statusCode());
        assertEquals(403,client.mutate("POST","/users/"+server.adminId+"/status",Map.of("status","SUSPENDED","reason","Denied")).statusCode());
    }
    @Test void administratorsCreateActualStaffAndManagerSubtypesWithoutGrantingAdminRole() throws Exception {
        for (String role:List.of("WAREHOUSE_STAFF","WAREHOUSE_MANAGER")) {
            String email=email();
            HttpResponse<String> created=admin.mutate("POST","/users",Map.of("email",email,"password",TEST_PASSWORD,"displayName","Synthetic operator","role",role));
            assertEquals(201,created.statusCode(),created.body());
            String id=server.json.readTree(created.body()).get("id").asText();
            User stored=server.context.getBean(UserRepository.class).findById(id).orElseThrow().getUser();
            if ("WAREHOUSE_STAFF".equals(role)) { assertInstanceOf(WarehouseStaff.class,stored); }
            else { assertInstanceOf(WarehouseManager.class,stored); }
            HttpTestServer.Client operator=server.client(); assertEquals(200,operator.login(email,TEST_PASSWORD).statusCode());
            assertEquals(403,operator.get("/users").statusCode());
            assertEquals(400,operator.mutate("PATCH","/me",Map.of("role","SYSTEM_ADMIN")).statusCode());
        }
        assertEquals(403,admin.mutate("POST","/users",Map.of("email",email(),"password",TEST_PASSWORD,"displayName","Forbidden admin","role","SYSTEM_ADMIN")).statusCode());
        assertInstanceOf(SystemAdmin.class,server.context.getBean(UserRepository.class).findById(server.adminId).orElseThrow().getUser());
    }
    @Test void adminUserSearchFilteringPaginationAndUnknownIdAreSafe() throws Exception {
        String email=email(); String id=active("TRADER",email);
        HttpResponse<String> search=admin.get("/users?role=TRADER&status=ACTIVE&q="+email+"&page=0&size=10&sort=email");
        assertEquals(200,search.statusCode(),search.body());
        assertEquals(1,server.json.readTree(search.body()).get("items").size());
        assertEquals(id,server.json.readTree(search.body()).get("items").get(0).get("id").asText());
        assertEquals(400,admin.get("/users?sort=password_hash").statusCode());
        assertEquals(400,admin.get("/users?size=101").statusCode());
        assertEquals(404,admin.get("/users/"+UUID.randomUUID()).statusCode());
        assertEquals(400,admin.get("/users/not-a-uuid").statusCode());
        assertEquals(200,admin.get("/users?q=%27%20OR%201%3D1%20--").statusCode());
    }
    @Test void administrativeProfileUpdateCannotChangeIdentityOrPrivileges() throws Exception {
        String email=email(); String id=active("FARMER",email);
        HttpResponse<String> changed=admin.mutate("PATCH","/users/"+id,Map.of("displayName","Admin-updated synthetic name"));
        assertEquals(200,changed.statusCode());
        assertEquals(id,server.json.readTree(changed.body()).get("id").asText());
        assertEquals(400,admin.mutate("PATCH","/users/"+id,Map.of("role","SYSTEM_ADMIN")).statusCode());
        assertEquals(403,admin.mutate("POST","/users/"+server.adminId+"/status",Map.of("status","SUSPENDED","reason","Self lockout denied")).statusCode());
    }
    @Test void deactivationInvalidatesSessionEvenIfReactivatedBeforeNextRequest() throws Exception {
        String email=email(); String id=active("FARMER",email);
        HttpTestServer.Client client=server.client(); assertEquals(200,client.login(email,TEST_PASSWORD).statusCode());
        assertEquals(200,admin.mutate("POST","/users/"+id+"/status",Map.of("status","SUSPENDED","reason","Synthetic suspension")).statusCode());
        assertEquals(401,server.client().login(email,TEST_PASSWORD).statusCode());
        assertEquals(200,admin.mutate("POST","/users/"+id+"/status",Map.of("status","ACTIVE","reason","Synthetic reactivation")).statusCode());
        assertEquals(401,client.get("/me").statusCode());
        assertEquals(200,server.client().login(email,TEST_PASSWORD).statusCode());
    }
    @Test void passwordChangeLogsOutAllSessionsAndRequiresOldPassword() throws Exception {
        String email=email(); active("TRADER",email);
        HttpTestServer.Client first=server.client(); HttpTestServer.Client second=server.client();
        assertEquals(200,first.login(email,TEST_PASSWORD).statusCode()); assertEquals(200,second.login(email,TEST_PASSWORD).statusCode());
        assertEquals(401,first.mutate("POST","/auth/password",Map.of("currentPassword","Wrong-test-password","newPassword","Changed-synthetic-pass!2026")).statusCode());
        assertEquals(204,first.mutate("POST","/auth/password",Map.of("currentPassword",TEST_PASSWORD,"newPassword","Changed-synthetic-pass!2026")).statusCode());
        assertEquals(401,first.get("/me").statusCode()); assertEquals(401,second.get("/me").statusCode());
        assertEquals(401,server.client().login(email,TEST_PASSWORD).statusCode());
        assertEquals(200,server.client().login(email,"Changed-synthetic-pass!2026").statusCode());
    }
    @Test void logoutInvalidatesAuthenticationAndOldCsrfToken() throws Exception {
        HttpTestServer.Client client=customer("FARMER");
        assertEquals(204,client.mutate("POST","/auth/logout",null).statusCode());
        assertEquals(401,client.get("/me").statusCode());
        assertEquals(403,client.mutate("POST","/auth/login",Map.of("email","admin@example.invalid","password",TEST_PASSWORD)).statusCode());
    }
    @Test void sessionIdRotatesOnLoginAndCookieHasLocalSecurityAttributes() throws Exception {
        String email=email(); active("FARMER",email);
        HttpTestServer.Client client=server.client(); client.csrf(); String before=client.sessionId();
        HttpResponse<String> response=client.mutate("POST","/auth/login",Map.of("email",email,"password",TEST_PASSWORD));
        assertEquals(200,response.statusCode());
        assertNotEquals(before,client.sessionId());
        String cookies=String.join(";",response.headers().allValues("set-cookie")).toLowerCase(Locale.ROOT);
        assertTrue(cookies.contains("httponly")); assertTrue(cookies.contains("samesite=lax")); assertFalse(cookies.contains("; secure"));
    }
    @Test void missingCsrfIsRejectedForRegistrationLoginAndProfileChanges() throws Exception {
        HttpTestServer.Client anonymous=server.client();
        HttpResponse<String> registration=anonymous.request("POST","/auth/register",registration("FARMER",email()),false,null,null);
        assertEquals(403,registration.statusCode()); assertEquals("CSRF_REJECTED",server.json.readTree(registration.body()).get("code").asText());
        assertEquals(403,anonymous.request("POST","/auth/login",Map.of("email","admin@example.invalid","password",TEST_PASSWORD),false,null,null).statusCode());
        HttpTestServer.Client customer=customer("TRADER");
        assertEquals(403,customer.request("PATCH","/me",Map.of("displayName","Denied"),false,null,UUID.randomUUID().toString()).statusCode());
    }
    @Test void loginClearsOldCsrfAndFreshTokenRestoresMutationAccess() throws Exception {
        String email=email(); active("FARMER",email);
        HttpTestServer.Client client=server.client(); client.csrf();
        assertEquals(200,client.mutate("POST","/auth/login",Map.of("email",email,"password",TEST_PASSWORD)).statusCode());
        assertEquals(403,client.mutate("PATCH","/me",Map.of("displayName","Old token denied")).statusCode());
        client.csrf();
        assertEquals(200,client.mutate("PATCH","/me",Map.of("displayName","Fresh token accepted")).statusCode());
    }
    @Test void corsAllowsOnlyConfiguredOriginAndCredentials() throws Exception {
        HttpTestServer.Client client=server.client();
        HttpResponse<String> allowed=client.request("GET","/auth/csrf",null,false,"http://localhost:5173",null);
        assertEquals(200,allowed.statusCode()); assertEquals("http://localhost:5173",allowed.headers().firstValue("access-control-allow-origin").orElseThrow());
        assertEquals("true",allowed.headers().firstValue("access-control-allow-credentials").orElseThrow());
        HttpResponse<String> denied=client.request("GET","/auth/csrf",null,false,"https://unapproved.example.invalid",null);
        assertEquals(403,denied.statusCode()); assertEquals("CORS_REJECTED",server.json.readTree(denied.body()).get("code").asText());
    }
    @Test void profileMutationsRequireIdempotencyAndRejectConflictingReplay() throws Exception {
        HttpTestServer.Client client=customer("TRADER");
        assertEquals(428,client.request("PATCH","/me",Map.of("displayName","Missing key"),true,null,null).statusCode());
        String key=UUID.randomUUID().toString();
        assertEquals(200,client.request("PATCH","/me",Map.of("displayName","First update"),true,null,key).statusCode());
        assertEquals(200,client.request("PATCH","/me",Map.of("displayName","First update"),true,null,key).statusCode());
        assertEquals(409,client.request("PATCH","/me",Map.of("displayName","Different update"),true,null,key).statusCode());
    }
    @Test void oversizedAndMalformedJsonAreRejectedWithoutLeakingPayload() throws Exception {
        HttpTestServer.Client client=server.client(); client.csrf();
        assertEquals(413,client.mutate("POST","/auth/login","{\"password\":\""+ "x".repeat(17000)+"\"}").statusCode());
        assertEquals(400,client.mutate("POST","/auth/login","{broken").statusCode());
    }
    @Test void sqliteUniqueAndForeignKeyConstraintsAreActive() throws Exception {
        String email=email(); String id=register("FARMER",email);
        JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO users(id,email,display_name,password_hash,role,status,created_at) SELECT ?,upper(email),display_name,password_hash,role,status,created_at FROM users WHERE id=?",UUID.randomUUID().toString(),id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO customer_profiles VALUES (?,?,?)",UUID.randomUUID().toString(),"SYNTHETIC","SYNTHETIC"));
        assertEquals(1,jdbc.queryForObject("PRAGMA foreign_keys",Integer.class));
    }
    @Test void accountAuditsExistAndCannotBeUpdatedOrDeleted() throws Exception {
        String email=email(); String id=active("FARMER",email);
        assertEquals(200,server.client().login(email,TEST_PASSWORD).statusCode());
        JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class);
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE entity_id=? AND operation='ACCOUNT_CREATED'",Integer.class,id)>0);
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE entity_id=? AND operation='AUTHENTICATION_SUCCEEDED'",Integer.class,id)>0);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("UPDATE audit_events SET summary='changed' WHERE entity_id=?",id));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("DELETE FROM audit_events WHERE entity_id=?",id));
    }
    @Test void secondBootstrapNeverResetsTheAdministrator() {
        AccountException error=assertThrows(AccountException.class, () -> server.context.getBean(AccountService.class)
                .bootstrapAdministrator("other-admin@example.invalid",TEST_PASSWORD,"Synthetic rejected administrator"));
        assertEquals(AccountException.Kind.CONFLICT,error.getKind());
    }
}

