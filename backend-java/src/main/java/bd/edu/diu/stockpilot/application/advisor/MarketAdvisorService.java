package bd.edu.diu.stockpilot.application.advisor;
import bd.edu.diu.stockpilot.advisor.*;
import bd.edu.diu.stockpilot.api.dto.AdvisorRequest;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.BillingApplicationService;
import bd.edu.diu.stockpilot.domain.enums.RecommendationAction;
import bd.edu.diu.stockpilot.domain.exception.StockPilotException;
import bd.edu.diu.stockpilot.infrastructure.ai.AISettings;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Snapshot/reserve, call outside the transaction, then reauthorize/revalidate and append. */
public final class MarketAdvisorService {
    private final AdvisorContextBuilder contexts;
    private final AdvisorProvider provider;
    private final AIRecommendationService rules;
    private final AISettings settings;
    private final AdvisorRepository repository;
    private final UserRepository users;
    private final StorageOperationsRepository audit;
    private final AccountService accounts;
    private final TransactionTemplate transactions;
    private final JsonMapper json;
    private final Clock clock;
    public MarketAdvisorService(AdvisorContextBuilder contexts,AdvisorProvider provider,AIRecommendationService rules,AISettings settings,AdvisorRepository repository,UserRepository users,StorageOperationsRepository audit,AccountService accounts,TransactionTemplate transactions,JsonMapper json,Clock clock) {
        this.contexts=contexts; this.provider=provider; this.rules=rules; this.settings=settings; this.repository=repository; this.users=users; this.audit=audit; this.accounts=accounts; this.transactions=transactions; this.json=json; this.clock=clock;
    }
    private static final class Pending {
        private final String job,context,hash,requestJson,requestHash,cached;
        private final AdvisorContext facts;
        private final long revision;
        private Pending(String job,String context,String hash,String requestJson,String requestHash,String cached,AdvisorContext facts,long revision) {
            this.job=job; this.context=context; this.hash=hash; this.requestJson=requestJson; this.requestHash=requestHash; this.cached=cached; this.facts=facts; this.revision=revision;
        }
    }
    private String id() { return UUID.randomUUID().toString(); }
    private String sha(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA256 unavailable",ex); }
    }
    private void conflict(String text) { throw new AccountException(AccountException.Kind.CONFLICT,text); }
    private String contextHash(String requestJson,AdvisorContext context) { return sha(requestJson+"|"+json.writeValueAsString(context.getFacts())); }
    private String cacheKey(String hash) { return sha(hash+"|"+settings.fingerprint()); }
    private BigDecimal money(BigDecimal value) {
        if (value==null) { return null; }
        if (value.scale() < -12 || value.scale()>3 || value.signum()<0 || value.compareTo(Checks.MAX_MONEY_BDT)>0) { throw new IllegalArgumentException("Invalid advisor expense"); }
        return Checks.money(value);
    }
    private void normalize(AdvisorRequest body) {
        body.setTransportBdt(money(body.getTransportBdt())); body.setHandlingBdt(money(body.getHandlingBdt())); body.setOtherCostBdt(money(body.getOtherCostBdt())); body.setPartialAdditionalExpenseBdt(money(body.getPartialAdditionalExpenseBdt()));
        if (body.getPartialSaleKg()!=null) {
            var value=body.getPartialSaleKg(); if (value.scale() < -12 || value.scale()>3 || value.compareTo(Checks.MAX_QUANTITY_KG)>0) { throw new IllegalArgumentException("Invalid partial quantity"); }
            body.setPartialSaleKg(Checks.quantity(value));
        }
        if (body.getForecastIds()==null) { body.setForecastIds(List.of()); }
        if (body.getForecastIds().size()>3) { throw new IllegalArgumentException("Supply up to3 forecasts"); }
        List<String> ids=new ArrayList<>(); for (String value:body.getForecastIds()) { ids.add(Checks.id(value)); } Collections.sort(ids); body.setForecastIds(ids);
        if (body.getLanguage()==null) { body.setLanguage(settings.language()); }
        if (!Set.of("en","bn").contains(body.getLanguage())) { throw new IllegalArgumentException("Language must be en or bn"); }
    }
    private Pending prepare(String actor,String batch,AdvisorRequest body,String key) {
        String owner=contexts.owner(actor,batch); long revision=accounts.requireActive(actor).getAuthenticationVersion();
        String requestJson=json.writeValueAsString(body),requestHash=sha(batch+"|"+requestJson); Instant now=clock.instant();
        var receipt=users.findReceipt(actor,"P10_ADVICE",key);
        if (receipt.isPresent()) {
            if (!receipt.get().getRequestHash().equals(requestHash)) { conflict("Idempotency key conflicts with previous advisor input"); }
            return new Pending(null,null,null,requestJson,requestHash,receipt.get().getResultId(),null,revision);
        }
        repository.abandonExpired(now); var old=repository.job(actor,key);
        if (old.isPresent()) { conflict("Advisor request already pending or abandoned; pending requests must finish, abandoned requests require a new key"); }
        AdvisorContext context=contexts.build(actor,batch,body); String hash=contextHash(requestJson,context),cache=cacheKey(hash);
        var cached=repository.cached(cache,now);
        if (cached.isPresent()) { audit.complete(actor,"P10_ADVICE",key,requestHash,cached.get(),now); return new Pending(null,null,null,requestJson,requestHash,cached.get(),null,revision); }
        if (repository.pending(cache)) { conflict("Equivalent advisor analysis is already in progress"); }
        if (repository.actorRequests(actor,now.minusSeconds(3600))>=settings.userHourly()) { throw new AccountException(AccountException.Kind.RATE_LIMITED,"Advisor hourly request limit reached"); }
        boolean external=context.isSufficient() && settings.availability().equals("CONFIGURED_NOT_VERIFIED");
        if (external) {
            Instant day=now.atZone(ZoneId.of("Asia/Dhaka")).toLocalDate().atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant(); var usage=repository.usage(day);
            if (((Number)usage.get("attempts")).longValue()+settings.retries()+1>settings.globalDaily() || ((Number)usage.get("tokens")).longValue()+settings.reservedTokens()>settings.dailyTokens()) { throw new AccountException(AccountException.Kind.RATE_LIMITED,"AI daily request or reserved usage limit reached"); }
        }
        String job=id(),contextId=id(); String factsJson=json.writeValueAsString(context.getFacts());
        if (factsJson.getBytes(StandardCharsets.UTF_8).length>12000) { throw new IllegalArgumentException("Analysis context exceeds provider input limit"); }
        repository.prepare(job,contextId,owner,batch,hash,requestJson,factsJson,actor,key,requestHash,cache,now,now.plusSeconds((long)settings.timeout()*(settings.retries()+1)+60),body.getForecastIds());
        if (external) { repository.reserve(job,actor,now,settings.retries()+1,settings.reservedTokens()); }
        return new Pending(job,contextId,hash,requestJson,requestHash,null,context,revision);
    }
    public Map<String,Object> generate(String actor,String batch,AdvisorRequest body,String key) {
        Checks.id(batch); if (key==null || !key.matches("[A-Za-z0-9_-]{8,128}")) { throw new AccountException(AccountException.Kind.PRECONDITION,"Idempotency-Key required"); }
        normalize(body); Pending pending=transactions.execute(s->prepare(actor,batch,body,key));
        if (pending.cached!=null) { return detail(actor,pending.cached); }
        AdvisorDecision decision; String origin,status;
        if (!pending.facts.isSufficient()) { decision=rules.local(pending.facts); origin=decision.getAction()==RecommendationAction.WITHDRAW ? "LOCAL_RULE_BASED" : "INSUFFICIENT_DATA"; status="DATA_INSUFFICIENT"; }
        else if (!settings.availability().equals("CONFIGURED_NOT_VERIFIED")) { decision=rules.local(pending.facts); origin="LOCAL_RULE_BASED"; status=settings.availability(); }
        else {
            try { decision=provider.recommend(pending.facts,body.getLanguage()); rules.validate(pending.facts,decision); origin="AI_GENERATED"; status="PROVIDER_OK"; }
            catch (ProviderFailure ex) { decision=rules.local(pending.facts); origin="LOCAL_RULE_BASED"; status=ex.getStatus(); }
        }
        return finish(actor,batch,body,key,pending,decision,origin,status);
    }
    private Map<String,Object> finish(String actor,String batch,AdvisorRequest body,String key,Pending pending,AdvisorDecision proposed,String source,String providerStatus) {
        String result=transactions.execute(s->{
            contexts.owner(actor,batch);
            if (accounts.requireActive(actor).getAuthenticationVersion()!=pending.revision) { throw new AccountException(AccountException.Kind.UNAUTHENTICATED,"Authentication changed while generating advice"); }
            AdvisorContext current=null;
            try { current=contexts.build(actor,batch,body); } catch (IllegalArgumentException | StockPilotException ex) { /* Authorized snapshot became unusable; preserve only stale, nonactionable advice. */ }
            AdvisorDecision decision=proposed; String origin=source,status=providerStatus;
            if (current==null || !pending.hash.equals(contextHash(pending.requestJson,current))) {
                decision=new AdvisorDecision(RecommendationAction.INSUFFICIENT_DATA,"NO_SALE",clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate(),BigDecimal.ZERO,List.of("DATA_LIMITATIONS")); origin="INSUFFICIENT_DATA"; status="STALE_CONTEXT";
            } else { rules.validate(pending.facts,decision); }
            Instant now=clock.instant(); int ttl=origin.equals("AI_GENERATED") ? settings.cacheSeconds() : Math.min(60,settings.cacheSeconds());
            String id=id(); Map<String,Object> fields=new LinkedHashMap<>(); fields.put("action",decision.getAction().name()); fields.put("scenario",decision.getScenarioId()); fields.put("review",decision.getReviewOn().toString()); fields.put("partial",decision.getPartialKg().toPlainString()); fields.put("explanation",rules.explain(decision,body.getLanguage())); fields.put("reasons",json.writeValueAsString(decision.getReasons()));
            fields.put("origin",origin); fields.put("providerStatus",status); fields.put("provider",settings.provider()); fields.put("model",settings.availability().equals("CONFIGURED_NOT_VERIFIED") ? settings.model() : "local-rules-v1"); fields.put("language",body.getLanguage()); fields.put("generated",now.toString()); fields.put("expires",now.plusSeconds(ttl).toString());
            repository.saveRecommendation(id,pending.context,fields); repository.complete(pending.job,id); audit.complete(actor,"P10_ADVICE",key,pending.requestHash,id,now); return id;
        });
        return detail(actor,result);
    }
    public Map<String,Object> availability(String actor) { accounts.requireActive(actor); return settings.safeView(); }
    private Map<String,Object> row(String actor,String id) { var row=repository.recommendation(Checks.id(id)); contexts.owner(actor,row.get("batch_id").toString()); return row; }
    private boolean current(String actor,Map<String,Object> row) {
        if (!Instant.parse(row.get("expires_at").toString()).isAfter(clock.instant()) || row.get("provider_status").equals("STALE_CONTEXT")) { return false; }
        try {
            AdvisorRequest body=json.readValue(row.get("request_json").toString(),AdvisorRequest.class);
            String hash=contextHash(row.get("request_json").toString(),contexts.build(actor,row.get("batch_id").toString(),body));
            return hash.equals(row.get("context_hash")) && cacheKey(hash).equals(row.get("cache_key"));
        } catch (IllegalArgumentException | StockPilotException ex) { return false; }
    }
    private Map<String,Object> view(String actor,Map<String,Object> row) {
        Map<String,Object> out=new LinkedHashMap<>();
        for (String field:List.of("id","context_id","batch_id","action","scenario_id","review_on","partial_kg","explanation","origin","provider_status","provider","model","language","generated_at","expires_at","verification_status")) { out.put(field,row.get(field)); }
        out.put("isCurrent",current(actor,row)); out.put("reasonCodes",json.readValue(row.get("reason_codes_json").toString(),List.class));
        @SuppressWarnings("unchecked") var facts=(Map<String,Object>)json.readValue(row.get("facts_json").toString(),Map.class);
        out.put("financialScenarios",facts.get("scenarios")); out.put("limitations",facts.get("limitations")); out.put("kind","ADVISORY_ONLY_ESTIMATED_NOT_REALIZED_PROFIT"); out.put("businessOperationExecuted",false); return out;
    }
    public Map<String,Object> detail(String actor,String id) { return transactions.execute(s->view(actor,row(actor,id))); }
    public Map<String,Object> context(String actor,String id) {
        return transactions.execute(s->{ var row=row(actor,id); var request=json.readValue(row.get("request_json").toString(),AdvisorRequest.class);
            return Map.of("contextId",row.get("context_id"),"batchId",row.get("batch_id"),"forecastIds",request.getForecastIds(),"facts",json.readValue(row.get("facts_json").toString(),Map.class),"isCurrent",current(actor,row)); });
    }
    public List<Map<String,Object>> history(String actor,String batch,int page,int size) {
        BillingApplicationService.page(page,size); return transactions.execute(s->{ contexts.owner(actor,Checks.id(batch)); List<Map<String,Object>> out=new ArrayList<>(); for (String id:repository.history(batch,page,size)) { out.add(view(actor,repository.recommendation(id))); } return out; });
    }
    public Map<String,Object> latest(String actor,String batch) {
        return transactions.execute(s->{ contexts.owner(actor,Checks.id(batch)); var ids=repository.history(batch,0,1); if (ids.isEmpty()) { throw new AccountException(AccountException.Kind.NOT_FOUND,"No recommendation has been generated"); } return view(actor,repository.recommendation(ids.get(0))); });
    }
}
