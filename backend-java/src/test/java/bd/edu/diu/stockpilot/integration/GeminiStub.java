package bd.edu.diu.stockpilot.integration;
import com.sun.net.httpserver.*;
import tools.jackson.databind.json.JsonMapper;
import java.net.*;import java.nio.charset.StandardCharsets;import java.math.BigDecimal;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicInteger;
/** Loopback only; controlled nonproduction tokens are never printed or copied to reports. */
final class GeminiStub implements AutoCloseable {
    final HttpServer server;
    final ExecutorService executor=Executors.newCachedThreadPool(r->{Thread t=new Thread(r);t.setDaemon(true);return t;});
    final JsonMapper json=JsonMapper.builder().build();final AtomicInteger calls=new AtomicInteger();final Map<String,Integer> used=new ConcurrentHashMap<>();
    GeminiStub() throws Exception {server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(executor);server.createContext("/v1beta/models/",this::handle);server.start();}
    String endpoint(){return "http://127.0.0.1:"+server.getAddress().getPort();}
    private void handle(HttpExchange exchange){try{calls.incrementAndGet();String key=exchange.getRequestHeaders().getFirst("x-goog-api-key");used.merge(key,1,Integer::sum);String input=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);int code=200;String output;
        if(key.contains("timeout")){Thread.sleep(1500);}
        if(key.contains("invalid")){code=403;output="{}";}else if(key.contains("limited")){code=429;output="{}";}else if(key.contains("unavailable")){code=503;output="{}";}else if(key.contains("malformed")){output="{";}else{
            String text;
            if(!input.contains("systemInstruction")){text="{\"ok\":true}";}else{var root=json.readTree(input);var facts=json.readTree(root.path("contents").get(0).path("parts").get(0).path("text").asText());@SuppressWarnings("unchecked")var scenarios=(Map<String,Map<String,Object>>)json.readValue(facts.path("scenarios").toString(),Map.class);String best="SELL_NOW";BigDecimal profit=new BigDecimal(scenarios.get(best).get("potentialProfitBdt").toString());for(var e:scenarios.entrySet()){if(!e.getKey().equals("NO_SALE")&&new BigDecimal(e.getValue().get("potentialProfitBdt").toString()).compareTo(profit)>0){best=e.getKey();profit=new BigDecimal(e.getValue().get("potentialProfitBdt").toString());}}
                String action=best.startsWith("PARTIAL_")?"PARTIAL_SELL":best.startsWith("HOLD_")?"HOLD":"SELL_NOW";Map<String,Object> response=new LinkedHashMap<>();response.put("action",key.contains("bad-action")?"AUTOMATIC_SALE":action);response.put("scenarioId",best);response.put("reviewOn",facts.path("businessDate").asText());response.put("partialQuantityKg",action.equals("PARTIAL_SELL")?scenarios.get(best).get("sellNowKg"):"0");response.put("reasonCodes",List.of(best.equals("SELL_NOW")?"CURRENT_OUTCOME_BEST":"FUTURE_OUTCOME_AVAILABLE","MARKET_UNCERTAINTY"));if(key.contains("invented-money")){response.put("profitBdt","9999");}text=json.writeValueAsString(response);}
            output=json.writeValueAsString(Map.of("candidates",List.of(Map.of("finishReason","STOP","content",Map.of("parts",List.of(Map.of("text",text)))))));
        }byte[] bytes=output.getBytes(StandardCharsets.UTF_8);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(code,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();}catch(Exception ex){exchange.close();}}
    public void close(){server.stop(0);executor.shutdownNow();}
}
