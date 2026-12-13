package bd.edu.diu.stockpilot.config;

import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.application.owned.OwnedInventoryService;
import bd.edu.diu.stockpilot.infrastructure.ai.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcProductConversations;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class ProductChatConfiguration {
    @Bean public ProductConversation productConversations(OwnedInventoryService owned,OwnedStorageRepository ownedRows,
        IntakeService intake,ProductOverviewService overview,CatalogRepository catalog,StorageOperationsRepository storage,
        BookingLedger bookings,MarketRepository markets,JdbcTemplate jdbc,TransactionTemplate tx,Clock clock,JsonMapper json,
        UserAISettingsService credentials,AdvisorRepository usage,Environment env) {
        var context=new ProductChatContext(owned,ownedRows,intake,overview,catalog,storage,bookings,markets,jdbc,tx,clock);
        String endpoint=env.matchesProfiles("test")?env.getProperty("stockpilot.ai.test-endpoint","https://generativelanguage.googleapis.com"):"https://generativelanguage.googleapis.com";
        var provider=(ProductConversation.Provider)(actor,language,input)->{
            var selected=tx.execute(status->{
                AISettings current;
                try { current=credentials.resolve(actor); }
                catch (CredentialStorageException failure) { throw new ProviderFailure("CREDENTIAL_STORAGE_UNAVAILABLE"); }
                if(!"CONFIGURED_NOT_VERIFIED".equals(current.availability())) throw new ProviderFailure(current.availability());
                Instant now=clock.instant(), day=now.atZone(BookingTerms.DHAKA).toLocalDate().atStartOfDay(BookingTerms.DHAKA).toInstant();
                var daily=usage.usage(day);
                long tests=credentials.connectionAttempts(day);
                if(usage.actorRequests(actor,now.minusSeconds(3600))>=current.userHourly()
                    || number(daily,"attempts")+tests+current.retries()+1>current.globalDaily()
                    || number(daily,"tokens")+tests*2256+current.reservedTokens()>current.dailyTokens())
                    throw new ProviderFailure("RATE_LIMITED");
                jdbc.update("INSERT INTO conversation_ai_usage VALUES(?,?,?,?,?)",UUID.randomUUID().toString(),actor,now.toString(),
                    current.retries()+1,current.reservedTokens());
                return current;
            });
            return new GeminiProvider(selected,json,endpoint).conversation(input,language);
        };
        return new ProductConversation(new JdbcProductConversations(jdbc,json),context,provider,clock,
            env.getProperty("stockpilot.chat.message-length",Integer.class,700),
            env.getProperty("stockpilot.chat.context-length",Integer.class,9000),
            env.getProperty("stockpilot.chat.recent-messages",Integer.class,6),
            env.getProperty("stockpilot.chat.response-length",Integer.class,1300));
    }

    private static long number(Map<String,Object> values,String key) { return ((Number)values.get(key)).longValue(); }
}

