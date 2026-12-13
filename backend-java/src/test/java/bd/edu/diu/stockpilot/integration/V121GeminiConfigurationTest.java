package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.infrastructure.ai.CredentialEncryptionService;
import bd.edu.diu.stockpilot.service.GeminiModels;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class V121GeminiConfigurationTest {
    private static final String ROOT="/me/ai-settings";
    private static final String FIXTURE="synthetic.auth:key-fixture_123";

    @Test void discoversAndTestsSelectedModelsWithoutExposingTheCredential() throws Exception {
        var listCalls=new AtomicInteger();
        var generationCalls=new AtomicInteger();
        var correctKey=new AtomicBoolean(true);
        var path=new AtomicReference<String>();
        var testBody=new AtomicReference<String>();
        var providerStatus=new AtomicInteger(200);
        var stub=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        stub.createContext("/v1beta/models", exchange -> {
            correctKey.compareAndSet(true,FIXTURE.equals(exchange.getRequestHeaders().getFirst("x-goog-api-key")));
            String response;
            int status=providerStatus.get();
            if (status==403) response="""
                {"error":{"status":"PERMISSION_DENIED","details":[{"reason":"API_KEY_SERVICE_BLOCKED"}]}}
                """;
            else if (exchange.getRequestMethod().equals("GET")) {
                listCalls.incrementAndGet();
                response=exchange.getRequestURI().getRawQuery().contains("pageToken=next%2Bpage") ? """
                    {"models":[
                      {"name":"models/gemini-fixture-flash-lite","displayName":"Fixture Efficient","supportedGenerationMethods":["generateContent"]},
                      {"name":"models/gemini-fixture-image","displayName":"Fixture Image","supportedGenerationMethods":["generateContent"]}
                    ]}
                    """ : """
                    {"nextPageToken":"next+page","models":[
                      {"name":"models/gemini-fixture-pro","displayName":"Fixture Pro","supportedGenerationMethods":["generateContent"]},
                      {"name":"models/gemini-fixture-embedding","supportedGenerationMethods":["embedContent"]}
                    ]}
                    """;
            } else {
                generationCalls.incrementAndGet();
                path.set(exchange.getRequestURI().getRawPath());
                testBody.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                response="""
                    {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\\"ok\\":true}"}]}}]}
                    """;
            }
            byte[] data=response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status,data.length);
            try (var output=exchange.getResponseBody()) { output.write(data); }
        });
        stub.start();
        try (var server=new HttpTestServer("stockpilot.database.target-version=15",
            "stockpilot.ai.test-endpoint=http://127.0.0.1:"+stub.getAddress().getPort(),
            "STOCKPILOT_AI_MODEL=", "STOCKPILOT_CREDENTIAL_MASTER_KEY="+Base64.getEncoder().encodeToString(new byte[32]))) {
            var client=server.client();
            assertEquals(200,client.login("admin@example.invalid",HttpTestServer.TEST_PASSWORD).statusCode());

            var blank=client.mutate("PUT",ROOT,Map.of("apiKey","   ","mode","AUTOMATIC"));
            assertEquals("AI_KEY_REQUIRED",server.json.readTree(blank.body()).path("code").asText());
            var saved=client.mutate("PUT",ROOT,Map.of("apiKey","  "+FIXTURE+"  ","mode","AUTOMATIC"));
            assertEquals(200,saved.statusCode());
            assertFalse(saved.body().contains(FIXTURE));
            assertEquals("NOT_TESTED",server.json.readTree(saved.body()).path("lastStatus").asText());
            assertEquals(0,listCalls.get()+generationCalls.get());
            var jdbc=server.context.getBean(JdbcTemplate.class);
            String encrypted=jdbc.queryForObject("SELECT encrypted_key FROM user_ai_settings WHERE user_id=?",String.class,server.adminId);
            assertFalse(encrypted.contains(FIXTURE));
            assertTrue(FIXTURE.equals(server.context.getBean(CredentialEncryptionService.class).decrypt(server.adminId,encrypted)));

            var discovered=client.mutate("POST",ROOT+"/models",Map.of());
            assertEquals(200,discovered.statusCode());
            var listing=server.json.readTree(discovered.body());
            assertEquals(2,listing.path("models").size());
            assertEquals("gemini-fixture-flash-lite",listing.path("automaticModel").asText());
            assertEquals(200,client.mutate("POST",ROOT+"/models",Map.of()).statusCode());
            assertEquals(2,listCalls.get());

            var manual=Map.of("mode","MANUAL","model","models/gemini-fixture-pro");
            assertEquals(200,client.mutate("PUT",ROOT,manual).statusCode());
            var test=client.mutate("POST",ROOT+"/test",manual);
            assertEquals(200,test.statusCode());
            assertEquals("CONNECTED",server.json.readTree(test.body()).path("connectionResult").asText());
            assertEquals("/v1beta/models/gemini-fixture-pro:generateContent",path.get());
            assertEquals(1,generationCalls.get());
            assertTrue(correctKey.get());
            assertTrue(testBody.get().contains("connection check"));
            assertFalse(testBody.get().contains(FIXTURE));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM user_ai_connection_tests",Integer.class));

            assertEquals(200,client.mutate("PUT",ROOT,Map.of("mode","AUTOMATIC")).statusCode());
            assertEquals("gemini-fixture-flash-lite",server.json.readTree(client.get(ROOT).body()).path("model").asText());
            providerStatus.set(403);
            var rejected=client.mutate("POST",ROOT+"/test",Map.of("mode","AUTOMATIC"));
            assertEquals("AI_PROJECT_RESTRICTED",server.json.readTree(rejected.body()).path("connectionResult").asText());
            assertFalse(rejected.body().contains("API_KEY_SERVICE_BLOCKED"));
        } finally { stub.stop(0); }
    }

    @Test void classifiesGoogleFailuresWithoutForwardingProviderText() {
        assertEquals("PROVIDER_AUTHENTICATION_FAILED",GeminiModels.failure(400,
            Map.of("error",Map.of("details",List.of(Map.of("reason","API_KEY_INVALID"))))));
        assertEquals("AI_GENERATION_UNSUPPORTED",GeminiModels.failure(404,
            Map.of("error",Map.of("message","model is not supported for generateContent"))));
        assertEquals("AI_MODEL_UNAVAILABLE",GeminiModels.failure(404,Map.of()));
        assertEquals("PROVIDER_RATE_LIMITED",GeminiModels.failure(429,Map.of()));
        assertEquals("PROVIDER_UNAVAILABLE",GeminiModels.failure(503,Map.of()));
    }
}

