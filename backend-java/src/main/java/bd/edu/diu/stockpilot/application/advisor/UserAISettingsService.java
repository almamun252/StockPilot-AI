package bd.edu.diu.stockpilot.application.advisor;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.infrastructure.ai.*;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import bd.edu.diu.stockpilot.advisor.ProviderFailure;

/** Only the authenticated owner may resolve or change a personal, write-only credential. */
public final class UserAISettingsService {
    private final AccountService accounts;
    private final UserAISettingsRepository repository;
    private final CredentialEncryptionService encryption;
    private final AISettings deployment;
    private final boolean personalEnabled,fallbackEnabled;
    private final TransactionTemplate transactions;
    private final StorageOperationsRepository audit;
    private final Clock clock;
    private final AdvisorRepository advisor;
    public UserAISettingsService(AccountService accounts,UserAISettingsRepository repository,CredentialEncryptionService encryption,AISettings deployment,boolean personalEnabled,boolean fallbackEnabled,TransactionTemplate transactions,StorageOperationsRepository audit,Clock clock,AdvisorRepository advisor) {
        this.accounts=accounts;this.repository=repository;this.encryption=encryption;this.deployment=deployment;this.personalEnabled=personalEnabled;this.fallbackEnabled=fallbackEnabled;this.transactions=transactions;this.audit=audit;this.clock=clock;this.advisor=advisor;
    }
    public void authorize(String owner) { if(accounts.requireActive(owner).getUser().getRole()==Role.WAREHOUSE_STAFF) { throw new AccountException(AccountException.Kind.FORBIDDEN,"Personal AI settings are available to product owners, managers and administrators"); } }
    public Map<String,Object> status(String owner) { return transactions.execute(s->{authorize(owner);var row=repository.find(owner);boolean configured=row.isPresent()&&row.get().get("encrypted_key")!=null;Map<String,Object> out=new LinkedHashMap<>();out.put("configured",configured);out.put("maskedKey",configured?"••••••••":null);out.put("model",deployment.model());out.put("provider","gemini");out.put("personalEnabled",personalEnabled);out.put("deploymentFallbackEnabled",fallbackEnabled);out.put("lastStatus",row.map(r->r.get("last_status")).orElse("NOT_CONFIGURED"));out.put("lastSuccessfulTestAt",row.map(r->r.get("last_success_at")).orElse(null));out.put("apiKeyCreationUrl","https://aistudio.google.com/apikey");return out;}); }
    public Map<String,Object> save(String owner,String key) {
        authorize(owner); if(key==null||!key.matches("[A-Za-z0-9_-]{16,512}")){throw new AccountException(AccountException.Kind.INVALID,"Enter a valid Gemini API key without spaces or line breaks");}
        return transactions.execute(s->{authorize(owner);repository.save(owner,encryption.encrypt(owner,key),clock.instant()); audit.complete(owner,"P12_AI_KEY_SAVE",UUID.randomUUID().toString(),"write-only",owner,clock.instant());return status(owner);});
    }
    public Map<String,Object> remove(String owner) { return transactions.execute(s->{authorize(owner);repository.remove(owner,clock.instant());audit.complete(owner,"P12_AI_KEY_REMOVE",UUID.randomUUID().toString(),"write-only",owner,clock.instant());return status(owner);}); }
    public AISettings resolve(String owner) { return transactions.execute(s->{authorize(owner);var row=repository.find(owner);
        if(personalEnabled&&row.isPresent()&&row.get().get("encrypted_key")!=null){return deployment.withCredential(encryption.decrypt(owner,row.get().get("encrypted_key").toString()),true).scoped("PERSONAL:"+owner+":"+row.get().get("revision"));}
        if(fallbackEnabled){return deployment.scoped("DEPLOYMENT:"+owner);}
        return deployment.withCredential("",false).scoped("LOCAL:"+owner);
    }); }
    public long connectionAttempts(Instant since) { return repository.allTestCount(since); }
    private static final class ConnectionTicket {
        private final String id; private final long revision,authenticationVersion;private final AISettings selected;
        private ConnectionTicket(String id,long revision,long authenticationVersion,AISettings selected){this.id=id;this.revision=revision;this.authenticationVersion=authenticationVersion;this.selected=selected;}
    }
    public Map<String,Object> test(String owner,Function<AISettings,String> connection) {
        ConnectionTicket ticket=transactions.execute(s->{
            authorize(owner);var row=repository.find(owner).orElseThrow(()->new AccountException(AccountException.Kind.PRECONDITION,"Save a personal key first"));
            if(row.get("encrypted_key")==null){throw new AccountException(AccountException.Kind.PRECONDITION,"Save a personal key first");}
            if(repository.testCount(owner,clock.instant().minusSeconds(3600))>=5){throw new AccountException(AccountException.Kind.RATE_LIMITED,"Connection test limit reached; try again later");}
            Instant day=clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate().atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant();long tests=repository.allTestCount(day);var usage=advisor.usage(day);
            if(((Number)usage.get("attempts")).longValue()+tests+1>deployment.globalDaily()||((Number)usage.get("tokens")).longValue()+(tests+1)*2256>deployment.dailyTokens()){throw new AccountException(AccountException.Kind.RATE_LIMITED,"AI daily request or reserved usage limit reached");}
            String id=UUID.randomUUID().toString();long revision=((Number)row.get("revision")).longValue();AISettings selected=personalEnabled?resolve(owner):deployment.withCredential("",false).scoped("LOCAL:"+owner);repository.reserveTest(id,owner,revision,clock.instant());return new ConnectionTicket(id,revision,accounts.requireActive(owner).getAuthenticationVersion(),selected);
        });
        String result;
        try { result=connection.apply(ticket.selected); } catch(ProviderFailure ex){result=ex.getStatus();} catch(CredentialStorageException ex){result="CREDENTIAL_STORAGE_UNAVAILABLE";}
        String safe=result;return transactions.execute(s->{authorize(owner);if(accounts.requireActive(owner).getAuthenticationVersion()!=ticket.authenticationVersion){throw new AccountException(AccountException.Kind.UNAUTHENTICATED,"Authentication changed during connection test");}repository.finishTest(ticket.id,owner,ticket.revision,safe,clock.instant());var out=new LinkedHashMap<>(status(owner));out.put("connectionResult",safe);return out;});
    }
}
