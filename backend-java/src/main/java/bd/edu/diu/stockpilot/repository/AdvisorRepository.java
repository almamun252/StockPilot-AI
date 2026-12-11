package bd.edu.diu.stockpilot.repository;
import java.time.Instant;
import java.util.*;
public interface AdvisorRepository {
    Optional<Map<String,Object>> job(String actor,String key);
    Optional<String> cached(String cacheKey,Instant now);
    boolean pending(String cacheKey);
    void abandonExpired(Instant now);
    long actorRequests(String actor,Instant since);
    Map<String,Object> usage(Instant since);
    void prepare(String job,String context,String owner,String batch,String contextHash,String requestJson,String factsJson,String actor,String key,String requestHash,String cacheKey,Instant at,Instant expiry,List<String> forecasts);
    void reserve(String job,String actor,Instant at,int attempts,int tokens);
    void saveRecommendation(String id,String context,Map<String,Object> fields);
    void complete(String job,String result);
    Map<String,Object> recommendation(String id);
    List<String> history(String batch,int page,int size);
}
