package bd.edu.diu.stockpilot.application.advisor;

import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.infrastructure.ai.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.GeminiModels;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.function.Function;

/** Only the authenticated owner may resolve or change a personal, write-only credential. */
public final class UserAISettingsService {
    private final AccountService accounts;
    private final UserAISettingsRepository repository;
    private final CredentialEncryptionService encryption;
    private final AISettings deployment;
    private final boolean personalEnabled, fallbackEnabled;
    private final TransactionTemplate transactions;
    private final StorageOperationsRepository audit;
    private final Clock clock;
    private final AdvisorRepository advisor;
    private final GeminiModels models = new GeminiModels();

    public UserAISettingsService(AccountService accounts, UserAISettingsRepository repository,
        CredentialEncryptionService encryption, AISettings deployment, boolean personalEnabled,
        boolean fallbackEnabled, TransactionTemplate transactions, StorageOperationsRepository audit,
        Clock clock, AdvisorRepository advisor) {
        this.accounts=accounts; this.repository=repository; this.encryption=encryption; this.deployment=deployment;
        this.personalEnabled=personalEnabled; this.fallbackEnabled=fallbackEnabled; this.transactions=transactions;
        this.audit=audit; this.clock=clock; this.advisor=advisor;
    }

    public void authorize(String owner) {
        if (accounts.requireActive(owner).getUser().getRole()==Role.WAREHOUSE_STAFF)
            throw new AccountException(AccountException.Kind.FORBIDDEN,"Personal AI settings require an eligible account");
    }

    public Map<String,Object> status(String owner) {
        return transactions.execute(s -> {
            authorize(owner);
            var row=stored(owner);
            boolean configured=row.get("encrypted_key")!=null;
            Map<String,Object> out=new LinkedHashMap<>();
            out.put("configured",configured);
            out.put("maskedKey",configured?"••••••••":null);
            out.put("model",configured?storedModel(row):"");
            out.put("mode",configured?Objects.toString(row.get("model_mode"),"AUTOMATIC"):"AUTOMATIC");
            out.put("provider","gemini");
            out.put("personalEnabled",personalEnabled);
            out.put("deploymentFallbackEnabled",fallbackEnabled);
            out.put("lastStatus",row.getOrDefault("last_status","NOT_CONFIGURED"));
            out.put("lastSuccessfulTestAt",row.get("last_success_at"));
            out.put("apiKeyCreationUrl","https://aistudio.google.com/apikey");
            return out;
        });
    }

    public Map<String,Object> save(String owner,String key) {
        return save(owner,key,null,null);
    }

    public Map<String,Object> save(String owner,String input,String mode,String requestedModel) {
        return transactions.execute(s -> {
            authorize(owner);
            var row=stored(owner);
            String key=credential(owner,input,row);
            if (mode==null && input==null) throw new ProviderFailure("AI_KEY_REQUIRED");

            String selected=mode==null?"":GeminiModels.selection(mode,requestedModel,models.cached(owner,key),
                input==null?storedModel(row):"");
            if (input!=null) repository.save(owner,encryption.encrypt(owner,key),clock.instant());
            if (mode!=null) repository.saveModel(owner,mode,selected,clock.instant());
            else if (row.get("model_mode")!=null) repository.saveModel(owner,"AUTOMATIC","",clock.instant());
            audit.complete(owner,"P12_AI_KEY_SAVE",UUID.randomUUID().toString(),"write-only",owner,clock.instant());
            return status(owner);
        });
    }

    public Map<String,Object> discover(String owner,String input,boolean refresh,GeminiProvider.Factory providers) {
        authorize(owner);
        if (!personalEnabled) throw new ProviderFailure("DISABLED");
        var row=stored(owner);
        String key=credential(owner,input,row);
        var provider=providers.create(deployment.withCredential(key,true));
        var available=models.discover(owner,key,refresh,provider::modelsPage);
        authorize(owner);
        return Map.of("models",available,"automaticModel",GeminiModels.automatic(available,input==null?storedModel(row):""));
    }

    public Map<String,Object> remove(String owner) {
        return transactions.execute(s -> {
            authorize(owner);
            repository.remove(owner,clock.instant());
            audit.complete(owner,"P12_AI_KEY_REMOVE",UUID.randomUUID().toString(),"write-only",owner,clock.instant());
            return status(owner);
        });
    }

    public AISettings resolve(String owner) {
        return transactions.execute(s -> {
            authorize(owner);
            var row=stored(owner);
            if (personalEnabled && row.get("encrypted_key")!=null)
                return deployment.withCredential(credential(owner,null,row),true).withModel(storedModel(row))
                    .scoped("PERSONAL:"+owner+":"+row.get("revision"));
            if (fallbackEnabled) return deployment.scoped("DEPLOYMENT:"+owner);
            return deployment.withCredential("",false).scoped("LOCAL:"+owner);
        });
    }

    public long connectionAttempts(Instant since) { return repository.allTestCount(since); }

    private record ConnectionTicket(String id,long revision,long authenticationVersion,AISettings selected) { }

    public Map<String,Object> test(String owner,Function<AISettings,String> connection) {
        return test(owner,null,null,null,connection);
    }

    public Map<String,Object> test(String owner,String input,String mode,String requestedModel,Function<AISettings,String> connection) {
        ConnectionTicket ticket=transactions.execute(s -> {
            authorize(owner);
            var row=stored(owner);
            String key=credential(owner,input,row);
            String storedModel=storedModel(row);
            String selectedModel=mode==null?storedModel:GeminiModels.selection(mode,requestedModel,models.cached(owner,key),
                input==null?storedModel:"");
            var selected=deployment.withCredential(key,personalEnabled).withModel(selectedModel);
            if (mode!=null && !selected.availability().equals("CONFIGURED_NOT_VERIFIED"))
                throw new ProviderFailure(selected.availability());
            Instant now=clock.instant(), hour=now.minusSeconds(3600);
            if (repository.testCount(owner,hour)>=5 || advisor.actorRequests(owner,hour)>=deployment.userHourly())
                throw new AccountException(AccountException.Kind.RATE_LIMITED,"Connection test limit reached; try again later");
            ZoneId zone=ZoneId.of("Asia/Dhaka");
            Instant day=now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant();
            long tests=repository.allTestCount(day);
            var usage=advisor.usage(day);
            if (((Number)usage.get("attempts")).longValue()+tests+1>deployment.globalDaily()
                || ((Number)usage.get("tokens")).longValue()+(tests+1)*2256>deployment.dailyTokens())
                throw new AccountException(AccountException.Kind.RATE_LIMITED,"AI daily request or reserved usage limit reached");
            boolean saved=input==null && row.get("encrypted_key")!=null && selectedModel.equals(storedModel)
                && (mode==null || mode.equals(Objects.toString(row.get("model_mode"),"AUTOMATIC")));
            long revision=saved?((Number)row.get("revision")).longValue():-1;
            String id=UUID.randomUUID().toString();
            repository.reserveTest(id,owner,revision,now);
            return new ConnectionTicket(id,revision,accounts.requireActive(owner).getAuthenticationVersion(),selected);
        });
        String result;
        try { result=connection.apply(ticket.selected()); }
        catch (ProviderFailure error) { result=error.getStatus(); }
        String outcome=result;
        return transactions.execute(s -> {
            authorize(owner);
            if (accounts.requireActive(owner).getAuthenticationVersion()!=ticket.authenticationVersion())
                throw new AccountException(AccountException.Kind.UNAUTHENTICATED,"Authentication changed during connection test");
            repository.finishTest(ticket.id(),owner,ticket.revision(),outcome,clock.instant());
            var out=new LinkedHashMap<>(status(owner));
            out.put("connectionResult",outcome);
            out.put("testedModel",ticket.selected().model());
            return out;
        });
    }

    private Map<String,Object> stored(String owner) { return repository.find(owner).orElseGet(Map::of); }

    private String storedModel(Map<String,Object> row) {
        return Objects.toString(row.get("model_id"),row.containsKey("model_mode")?"":deployment.model());
    }

    private String credential(String owner,String input,Map<String,Object> row) {
        if (input!=null) return GeminiModels.credential(input);
        Object protectedKey=row.get("encrypted_key");
        return GeminiModels.credential(protectedKey==null?null:encryption.decrypt(owner,protectedKey.toString()));
    }
}
