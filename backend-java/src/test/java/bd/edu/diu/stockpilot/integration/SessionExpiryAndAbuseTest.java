package bd.edu.diu.stockpilot.integration;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SessionExpiryAndAbuseTest {
    @Test void idleSessionExpiresAndHttpLimitsRejectRepeatedAttempts() throws Exception {
        try (HttpTestServer server=new HttpTestServer("server.servlet.session.timeout=1s",
                "stockpilot.security.login-limit=3","stockpilot.security.registration-limit=1")) {
            HttpTestServer.Client client=server.client();
            assertEquals(200,client.login("admin@example.invalid",HttpTestServer.TEST_PASSWORD).statusCode());
            Thread.sleep(2100); // Exercises actual container expiration rather than a mocked clock.
            assertEquals(401,client.get("/me").statusCode());
            assertEquals(401,client.login("absent@example.invalid","Synthetic-wrong-password").statusCode());
            assertEquals(401,client.login("absent@example.invalid","Synthetic-wrong-password").statusCode());
            assertEquals(429,client.login("absent@example.invalid","Synthetic-wrong-password").statusCode());
            client.csrf();
            Map<String,String> registration=Map.of("email","limited@example.invalid","password",HttpTestServer.TEST_PASSWORD,
                    "displayName","Synthetic","role","FARMER","phone","Synthetic","address","Synthetic");
            assertEquals(201,client.mutate("POST","/auth/register",registration).statusCode());
            assertEquals(429,client.mutate("POST","/auth/register",registration).statusCode());
        }
    }
}
