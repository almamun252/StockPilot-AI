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
        return new AISettings(env.getProperty("STOCKPILOT_AI_ENABLED",Boolean.class,false),env.getProperty("STOCKPILOT_AI_PROVIDER","gemini"),env.getProperty("GEMINI_API_KEY",""),env.getProperty("STOCKPILOT_AI_MODEL",""),env.getProperty("STOCKPILOT_AI_LANGUAGE","en"),number(env,"STOCKPILOT_AI_TIMEOUT_SECONDS",10),number(env,"STOCKPILOT_AI_MAX_OUTPUT_TOKENS",1024),number(env,"STOCKPILOT_AI_RETRY_ATTEMPTS",1),number(env,"STOCKPILOT_AI_USER_HOURLY_REQUESTS",10),number(env,"STOCKPILOT_AI_GLOBAL_DAILY_REQUESTS",100),number(env,"STOCKPILOT_AI_DAILY_TOKEN_BUDGET",1000000),number(env,"STOCKPILOT_AI_CACHE_SECONDS",300));
    }
    @Bean public AdvisorProvider advisorProvider(AISettings settings,JsonMapper json) { return new GeminiProvider(settings,json); }
    @Bean public AIRecommendationService aiRecommendationService() { return new AIRecommendationService(); }
    @Bean public AdvisorRepository advisorRepository(JdbcTemplate jdbc) { return new JdbcAdvisorRepository(jdbc); }
    @Bean public AdvisorContextBuilder advisorContextBuilder(AccountService accounts,IntakeService intake,CatalogRepository catalog,MarketRepository markets,StorageOperationsRepository storage,InventoryProfitProjectionService projections,BatchDomainLoader loader,Clock clock) { return new AdvisorContextBuilder(accounts,intake,catalog,markets,storage,projections,loader,clock); }
    @Bean public MarketAdvisorService marketAdvisorService(AdvisorContextBuilder contexts,AdvisorProvider provider,AIRecommendationService rules,AISettings settings,AdvisorRepository repository,UserRepository users,StorageOperationsRepository audit,AccountService accounts,TransactionTemplate tx,JsonMapper json,Clock clock) { return new MarketAdvisorService(contexts,provider,rules,settings,repository,users,audit,accounts,tx,json,clock); }
}
