package bd.edu.diu.stockpilot.infrastructure.persistence;
import bd.edu.diu.stockpilot.repository.AdvisorRepository;
import bd.edu.diu.stockpilot.application.account.AccountException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Instant;
import java.util.*;
public final class JdbcAdvisorRepository implements AdvisorRepository {
    private final JdbcTemplate jdbc;
    public JdbcAdvisorRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Override public Optional<Map<String,Object>> job(String actor,String key) { return jdbc.queryForList("SELECT * FROM advisor_jobs WHERE actor_id=? AND idempotency_key=?",actor,key).stream().findFirst(); }
    @Override public Optional<String> cached(String key,Instant now) { return jdbc.query("SELECT r.id FROM advisor_jobs j JOIN advisor_recommendations r ON r.id=j.result_id WHERE j.cache_key=? AND j.status='COMPLETED' AND r.expires_at>? ORDER BY r.generated_at DESC,r.rowid DESC LIMIT 1",(r,n)->r.getString(1),key,now.toString()).stream().findFirst(); }
    @Override public boolean pending(String key) { return jdbc.queryForObject("SELECT COUNT(*) FROM advisor_jobs WHERE cache_key=? AND status='PENDING'",Integer.class,key)>0; }
    @Override public void abandonExpired(Instant now) { jdbc.update("UPDATE advisor_jobs SET status='ABANDONED' WHERE status='PENDING' AND expires_at<=?",now.toString()); }
    @Override public long actorRequests(String actor,Instant since) { long requests=jdbc.queryForObject("SELECT COUNT(*) FROM advisor_jobs WHERE actor_id=? AND created_at>=?",Long.class,actor,since.toString());
        if(jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='v3_ai_jobs'",Integer.class)>0) requests+=jdbc.queryForObject("SELECT COUNT(*) FROM v3_ai_jobs WHERE actor_id=? AND created_at>=?",Long.class,actor,since.toString());
        if(jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='conversation_ai_usage'",Integer.class)>0)
            requests+=jdbc.queryForObject("SELECT COUNT(*) FROM conversation_ai_usage WHERE actor_id=? AND created_at>=?",Long.class,actor,since.toString());
        if(jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='user_ai_connection_tests'",Integer.class)>0)
            requests+=jdbc.queryForObject("SELECT COUNT(*) FROM user_ai_connection_tests WHERE user_id=? AND requested_at>=?",Long.class,actor,since.toString());
        return requests; }
    @Override public Map<String,Object> usage(Instant since) { var result=jdbc.queryForMap("SELECT COALESCE(SUM(reserved_attempts),0) AS attempts,COALESCE(SUM(reserved_tokens),0) AS tokens FROM advisor_usage WHERE created_at>=?",since.toString());
        if(jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='v3_ai_jobs'",Integer.class)>0) {
            var care=jdbc.queryForMap("SELECT COALESCE(SUM(reserved_attempts),0) AS attempts,COALESCE(SUM(reserved_tokens),0) AS tokens FROM v3_ai_jobs WHERE created_at>=?",since.toString());
            result.put("attempts",Math.addExact(((Number)result.get("attempts")).longValue(),((Number)care.get("attempts")).longValue()));
            result.put("tokens",Math.addExact(((Number)result.get("tokens")).longValue(),((Number)care.get("tokens")).longValue()));
        }
        if(jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='conversation_ai_usage'",Integer.class)>0) {
            var chat=jdbc.queryForMap("SELECT COALESCE(SUM(reserved_attempts),0) AS attempts,COALESCE(SUM(reserved_tokens),0) AS tokens FROM conversation_ai_usage WHERE created_at>=?",since.toString());
            result.put("attempts",Math.addExact(((Number)result.get("attempts")).longValue(),((Number)chat.get("attempts")).longValue()));
            result.put("tokens",Math.addExact(((Number)result.get("tokens")).longValue(),((Number)chat.get("tokens")).longValue()));
        }
        return result; }
    @Override public void prepare(String job,String context,String owner,String batch,String hash,String requestJson,String factsJson,String actor,String key,String requestHash,String cacheKey,Instant at,Instant expiry,List<String> forecasts) {
        jdbc.update("INSERT INTO advisor_contexts VALUES (?,?,?,?,?,?,?)",context,owner,batch,hash,requestJson,factsJson,at.toString());
        for (String forecast:forecasts) { jdbc.update("INSERT INTO advisor_context_forecasts VALUES (?,?)",context,forecast); }
        jdbc.update("INSERT INTO advisor_jobs VALUES (?,?,?,?,?,?,'PENDING',?,?,NULL)",job,context,actor,key,requestHash,cacheKey,at.toString(),expiry.toString());
    }
    @Override public void reserve(String job,String actor,Instant at,int attempts,int tokens) { jdbc.update("INSERT INTO advisor_usage VALUES (?,?,?,?,?)",job,actor,at.toString(),attempts,tokens); }
    @Override public void saveRecommendation(String id,String context,Map<String,Object> f) {
        jdbc.update("INSERT INTO advisor_recommendations VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'UNVERIFIED_PENDING_PHASE12')",id,context,f.get("action"),f.get("scenario"),f.get("review"),f.get("partial"),f.get("explanation"),f.get("reasons"),f.get("origin"),f.get("providerStatus"),f.get("provider"),f.get("model"),f.get("language"),f.get("generated"),f.get("expires"));
    }
    @Override public void complete(String job,String result) { if (jdbc.update("UPDATE advisor_jobs SET status='COMPLETED',result_id=? WHERE id=? AND status='PENDING'",result,job)!=1) { throw new AccountException(AccountException.Kind.CONFLICT,"Advisor request no longer pending"); } }
    @Override public Map<String,Object> recommendation(String id) {
        var rows=jdbc.queryForList("SELECT r.*,c.owner_id,c.batch_id,c.context_hash,c.request_json,c.facts_json,c.created_at AS context_created_at,j.cache_key FROM advisor_recommendations r JOIN advisor_contexts c ON c.id=r.context_id JOIN advisor_jobs j ON j.result_id=r.id WHERE r.id=?",id);
        if (rows.isEmpty()) { throw new AccountException(AccountException.Kind.NOT_FOUND,"Recommendation not found"); } return rows.get(0);
    }
    @Override public List<String> history(String batch,int page,int size) { return jdbc.query("SELECT r.id FROM advisor_recommendations r JOIN advisor_contexts c ON c.id=r.context_id WHERE c.batch_id=? ORDER BY r.generated_at DESC,r.rowid DESC LIMIT ? OFFSET ?",(r,n)->r.getString(1),batch,size,page*size); }
}
