package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.advisor.*;
import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.market.InventoryProfitProjectionService;
import bd.edu.diu.stockpilot.application.operations.BatchDomainLoader;
import bd.edu.diu.stockpilot.application.advisor.*;
import bd.edu.diu.stockpilot.infrastructure.ai.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcAdvisorRepository;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcUserAISettingsRepository;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
@Configuration
public class AIConfiguration {
    private int number(Environment env,String name,int fallback) { return env.getProperty(name,Integer.class,fallback); }
    @Bean public AISettings aiSettings(Environment env) {
        return new AISettings(env.getProperty("STOCKPILOT_AI_ENABLED",Boolean.class,false),env.getProperty("STOCKPILOT_AI_PROVIDER","gemini"),env.getProperty("GEMINI_API_KEY",""),env.getProperty("STOCKPILOT_AI_MODEL","").isBlank()?"gemini-4-hydrogen":env.getProperty("STOCKPILOT_AI_MODEL"),env.getProperty("STOCKPILOT_AI_LANGUAGE","en"),number(env,"STOCKPILOT_AI_TIMEOUT_SECONDS",10),number(env,"STOCKPILOT_AI_MAX_OUTPUT_TOKENS",1024),number(env,"STOCKPILOT_AI_RETRY_ATTEMPTS",1),number(env,"STOCKPILOT_AI_USER_HOURLY_REQUESTS",10),number(env,"STOCKPILOT_AI_GLOBAL_DAILY_REQUESTS",100),number(env,"STOCKPILOT_AI_DAILY_TOKEN_BUDGET",1000000),number(env,"STOCKPILOT_AI_CACHE_SECONDS",300));
    }
    private String testEndpoint(Environment env) { return env.matchesProfiles("test")?env.getProperty("stockpilot.ai.test-endpoint","https://generativelanguage.googleapis.com"):"https://generativelanguage.googleapis.com"; }
    @Bean public AdvisorProvider advisorProvider(AISettings settings,JsonMapper json) { return new GeminiProvider(settings,json); }
    @Bean public UserAISettingsRepository userAISettingsRepository(JdbcTemplate jdbc) { return new JdbcUserAISettingsRepository(jdbc); }
    @Bean public CredentialEncryptionService credentialEncryptionService(Environment env,UserAISettingsRepository repository) {
        String local=System.getenv("LOCALAPPDATA"); if(local==null||local.isBlank()){local=java.nio.file.Path.of(System.getProperty("user.home"),".local","share").toString();}
        var keyFile=java.nio.file.Path.of(env.getProperty("stockpilot.credentials.key-file",java.nio.file.Path.of(local,"StockPilotAI","secrets","master.key").toString()));
        return new CredentialEncryptionService(env.getProperty("STOCKPILOT_CREDENTIAL_MASTER_KEY",""),keyFile,repository);
    }
    @Bean public UserAISettingsService userAISettingsService(AccountService accounts,UserAISettingsRepository repository,CredentialEncryptionService encryption,AISettings settings,Environment env,TransactionTemplate tx,StorageOperationsRepository audit,Clock clock,AdvisorRepository advisor) { return new UserAISettingsService(accounts,repository,encryption,settings,env.getProperty("STOCKPILOT_AI_PERSONAL_ENABLED",Boolean.class,true),env.getProperty("STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED",Boolean.class,false),tx,audit,clock,advisor); }
    @Bean public java.util.function.Function<AISettings,String> geminiConnection(Environment env,JsonMapper json) { return selected->new GeminiProvider(selected,json,testEndpoint(env)).testConnection(); }
    @Bean public AIRecommendationService aiRecommendationService() { return new AIRecommendationService(); }
    @Bean public AdvisorRepository advisorRepository(JdbcTemplate jdbc) { return new JdbcAdvisorRepository(jdbc); }
    @Bean public AdvisorContextBuilder advisorContextBuilder(AccountService accounts,IntakeService intake,CatalogRepository catalog,MarketRepository markets,StorageOperationsRepository storage,InventoryProfitProjectionService projections,BatchDomainLoader loader,Clock clock,bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment demo) { return new AdvisorContextBuilder(accounts,intake,catalog,markets,storage,projections,loader,clock,demo.enabled()); }
    @Bean public MarketAdvisorService marketAdvisorService(AdvisorContextBuilder contexts,AdvisorProvider provider,AIRecommendationService rules,AISettings settings,AdvisorRepository repository,UserRepository users,StorageOperationsRepository audit,AccountService accounts,TransactionTemplate tx,JsonMapper json,Clock clock,UserAISettingsService personal,Environment env) { return new MarketAdvisorService(contexts,provider,rules,settings,repository,users,audit,accounts,tx,json,clock,personal,selected->new GeminiProvider(selected,json,testEndpoint(env))); }
}
