package bd.edu.diu.stockpilot.infrastructure.ai;
import java.util.*;
import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import bd.edu.diu.stockpilot.service.GeminiModels;
/** Secrets stay private and are never part of availability metadata or toString. */
public final class AISettings {
    private final boolean enabled;
    private final String provider,key,model,language;
    private final int timeout,tokens,retries,userHourly,globalDaily,dailyTokens,cacheSeconds;
    public AISettings(boolean enabled,String provider,String key,String model,String language,int timeout,int tokens,int retries,int userHourly,int globalDaily,int dailyTokens,int cacheSeconds) {
        this.enabled=enabled; this.provider=provider; this.key=key; this.model=model==null?"":model.strip(); this.language=language;
        if (timeout<1 || timeout>30 || tokens<128 || tokens>4096 || retries<0 || retries>2 || userHourly<1 || userHourly>100 || globalDaily<1 || globalDaily>10000 || dailyTokens<1000 || dailyTokens>100000000 || cacheSeconds<30 || cacheSeconds>900 || !Set.of("en","bn").contains(language)) { throw new IllegalArgumentException("Invalid bounded AI configuration"); }
        this.timeout=timeout; this.tokens=tokens; this.retries=retries; this.userHourly=userHourly; this.globalDaily=globalDaily; this.dailyTokens=dailyTokens; this.cacheSeconds=cacheSeconds;
    }
    private String scope="DEPLOYMENT";
    public AISettings scoped(String value) { AISettings copy=withCredential(key,enabled);copy.scope=value;return copy; }
    public AISettings withCredential(String value,boolean active) { return new AISettings(active,provider,value,model,language,timeout,tokens,retries,userHourly,globalDaily,dailyTokens,cacheSeconds); }
    public AISettings withModel(String selected) {
        return new AISettings(enabled,provider,key,selected,language,timeout,tokens,retries,userHourly,globalDaily,dailyTokens,cacheSeconds);
    }
    public String availability() {
        if (!enabled) { return "DISABLED"; } if (!"gemini".equals(provider)) { return "UNSUPPORTED_PROVIDER"; }
        try { GeminiModels.credential(key); } catch (ProviderFailure failure) { return "MISSING_OR_INVALID_KEY"; }
        if (model.isBlank()) return "MODEL_NOT_CONFIGURED";
        try { GeminiModels.modelId(model); } catch (ProviderFailure failure) { return "MODEL_NOT_CONFIGURED"; }
        return "CONFIGURED_NOT_VERIFIED";
    }
    String key() { return key; }
    public String model() { return model; }
    public String provider() { return provider; }
    public String language() { return language; }
    public int timeout() { return timeout; }
    public int tokens() { return tokens; }
    public int retries() { return retries; }
    public int userHourly() { return userHourly; }
    public int globalDaily() { return globalDaily; }
    public int dailyTokens() { return dailyTokens; }
    public int cacheSeconds() { return cacheSeconds; }
    public int reservedTokens() { return (20000+tokens+2048)*(retries+1); }
    public String fingerprint() { return String.join("|",availability(),provider,model,String.valueOf(tokens),String.valueOf(retries),"advisor-v1",scope); }
    public Map<String,Object> safeView() { return Map.of("status",availability(),"provider",provider,"model",model,"liveVerificationPerformed",false,"defaultLanguage",language,"timeoutSeconds",timeout,"maximumOutputTokens",tokens); }
}
