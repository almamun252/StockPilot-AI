package bd.edu.diu.stockpilot.application.owned;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.domain.owned.ProductCareGuide;
import bd.edu.diu.stockpilot.infrastructure.ai.AISettings;
import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;
/** Snapshot and reserve inside a transaction; provider calls never hold a SQLite write lock. */
public final class ProductCareService {
    private final OwnedInventoryService inventory;
    private final WarehouseBusinessService business;
    private final OwnedStorageRepository repository;
    private final AccountService accounts;
    private final CatalogRepository catalog;
    private final IntakeService intake;
    private final StorageOperationsRepository storage;
    private final AdvisorRepository usage;
    private final UserAISettingsService credentials;
    private final AISettings limits;
    private final Function<AISettings,ProductCareProvider> providers;
    private final TransactionTemplate transactions;
    private final RecordedOperations operations;
    private final JsonMapper json;
    private final Clock clock;
    public ProductCareService(OwnedInventoryService inventory,WarehouseBusinessService business,OwnedStorageRepository repository,AccountService accounts,CatalogRepository catalog,IntakeService intake,StorageOperationsRepository storage,AdvisorRepository usage,UserAISettingsService credentials,AISettings limits,Function<AISettings,ProductCareProvider> providers,TransactionTemplate transactions,RecordedOperations operations,JsonMapper json,Clock clock) {
        this.inventory=inventory;
        this.business=business;
        this.repository=repository;
        this.accounts=accounts;
        this.catalog=catalog;
        this.intake=intake;
        this.storage=storage;
        this.usage=usage;
        this.credentials=credentials;
        this.limits=limits;
        this.providers=providers;
        this.transactions=transactions;
        this.operations=operations;
        this.json=json;
        this.clock=clock;
    }
    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        }
        catch(NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA256 unavailable",error);
        }
    }
    private Map<String,Object> context(String actor,String type,String subject,String purpose,String projection) {
        accounts.requireActive(actor);
        Map<String,Object> facts;
        if(type.equals("OWNED")) {
            var row=inventory.requireStock(actor,subject);
            var conditions=repository.history(subject,"conditions");
            facts=fields("product",row.get("product_name"),"variety",row.get("variety"),"origin",row.get("origin"),"originOn",row.get("origin_on"),"storedOn",row.get("stored_on"),"packaging",row.get("packaging"),"stockVersion",row.get("version"),"quantityKg",quantity(row,"remaining_grams").toPlainString());
            facts.put("condition",conditions.isEmpty()?"UNKNOWN":conditions.get(0).get("condition"));
            facts.put("lastObservation",conditions.isEmpty()?null:fields("condition",conditions.get(0).get("condition"),"notes",conditions.get(0).get("notes"),"observedAt",conditions.get(0).get("observed_at"),"temperatureCelsius",decimal(amount(conditions.get(0),"temperature_centi")),"humidityPercent",decimal(amount(conditions.get(0),"humidity_centi")),"nextInspectionOn",conditions.get(0).get("review_on")));
            if(row.get("location_id")!=null) {
                var location=repository.location(row.get("location_id").toString());
                facts.put("storage",fields("context","PERSONAL","environment",location.get("environment"),"temperatureCelsius",decimal(amount(location,"temperature_centi")),"humidityPercent",decimal(amount(location,"humidity_centi")),"ventilation",location.get("ventilation"),"revision",location.get("version")));
            }
            else {
                var unit=catalog.unit(row.get("unit_id").toString());
                facts.put("storage",fields("context","OWN_COMMERCIAL","environment",unit.getDomain().getStorageType().name(),"configuredMinimumCelsius",decimal(unit.getDomain().getConditions().getMinimumCelsius()),"configuredMaximumCelsius",decimal(unit.getDomain().getConditions().getMaximumCelsius()),"actualTemperature","UNKNOWN","actualHumidity","UNKNOWN","ventilation",unit.getDomain().getConditions().hasAirflow()));
            }
        }
        else if(type.equals("WAREHOUSE_BATCH")) {
            var batch=intake.batch(actor,Checks.id(subject));
            var request=intake.request(actor,batch.getRequestId());
            var product=catalog.product(request.getProductId());
            var unit=catalog.unit(batch.getUnitId());
            var history=storage.quality(subject);
            Map<String,Object> latest=history.isEmpty()?null:history.get(0);
            facts=fields("product",product.getDomain().getName(),"variety",null,"originOn",null,"storedOn",batch.getDepositedAt().toString(),"quantityKg",batch.getRemainingKg().toPlainString(),"stockVersion",batch.getVersion(),"condition",latest==null?"UNKNOWN":latest.get("condition"),"lastObservation",latest==null?null:fields("condition",latest.get("condition"),"observedAt",latest.get("inspected_at"),"temperatureCelsius",decimal(amount(latest,"temperature_centi_c")),"nextInspectionOn",latest.get("review_on")),"storage",fields("context","THIRD_PARTY","environment",unit.getDomain().getStorageType().name(),"actualHumidity","UNKNOWN","ventilation",unit.getDomain().getConditions().hasAirflow()));
        }
        else if(type.equals("STORAGE_COMPARISON")) {
            var projectionRow=repository.projection(Checks.id(subject));
            if(!actor.equals(projectionRow.get("owner_id"))||!"STORAGE_COMPARISON".equals(projectionRow.get("kind"))) throw new AccountException(AccountException.Kind.FORBIDDEN,"Own storage comparison required");
            facts=fields("javaStorageComparison",json.readValue(projectionRow.get("result_json").toString(),Map.class));
        }
        else if(type.equals("BUSINESS")) {
            var summary=new LinkedHashMap<>(business.summary(actor,subject));
            summary.remove("warehouseId");
            @SuppressWarnings("unchecked") var expenseRows=(List<Map<String,Object>>)summary.get("expenses");
            List<Map<String,Object>> expenses=new ArrayList<>();
            for(var expense:expenseRows)expenses.add(fields("category",expense.get("category"),"amountBdt",decimal(amount(expense,"amount_paisa")),"spentOn",expense.get("spent_on")));
            summary.put("expenses",expenses);
            @SuppressWarnings("unchecked") var unitRows=(List<Map<String,Object>>)summary.get("units");
            List<Map<String,Object>> units=new ArrayList<>();
            for(var unit:unitRows)units.add(fields("code",unit.get("name"),"capacityKg",unit.get("capacityKg"),"occupiedKg",unit.get("occupiedKg"),"availableKg",unit.get("availableKg")));
            summary.put("units",units);
            facts=fields("business",summary);
        }
        else throw new IllegalArgumentException("Unknown guidance context");
        if(projection!=null) {
            var row=repository.projection(Checks.id(projection));
            if(!actor.equals(row.get("owner_id")) || !subject.equals(row.get("stock_id"))) throw new AccountException(AccountException.Kind.FORBIDDEN,"Own comparison required");
            facts.put("javaComparison",json.readValue(row.get("result_json").toString(),Map.class));
        }
        facts.put("uncertainty","No verified agricultural reference rules are configured. Provider output is unverified advice, not a scientific source or food-safety assessment.");
        return facts;
    }
    private boolean known(Map<String,Object> facts) {
        if(facts.get("variety")==null || Set.of("UNKNOWN","SPOILAGE","UNUSUAL_SMELL","PESTS").contains(String.valueOf(facts.get("condition")))) return false;
        if(!(facts.get("storage") instanceof Map<?,?> location)) return false;
        return !"UNKNOWN".equals(location.get("environment"));
    }
    public List<Map<String,Object>> history(String actor,String type,String subject) {
        return transactions.execute(s->{
            context(actor,type,subject,"CARE",null);
            List<Map<String,Object>> result=new ArrayList<>();
            for(var row:repository.jobs(actor,type,subject)) result.add(view(row));
            return result;
        }
        );
    }
    private Map<String,Object> view(Map<String,Object> row) {
        return fields("id",row.get("id"),"status",row.get("status"),"purpose",row.get("purpose"),"language",row.get("language"),"generatedAt",row.get("created_at"),"providerSource",row.get("status").equals("GENERATED")?"GEMINI_UNVERIFIED_SUGGESTIONS":"AI_UNAVAILABLE_NO_LOCAL_CARE_RULES","context",json.readValue(row.get("context_json").toString(),Map.class),"guide",row.get("result_json")==null?null:json.readValue(row.get("result_json").toString(),Map.class));
    }
    public Map<String,Object> generate(String actor,String type,String subject,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"language","purpose","projectionId");
        String language=body.text("language",2,true),purpose=body.text("purpose",30,true),projection=body.text("projectionId",36,false);
        if(!Set.of("en","bn").contains(language)||!Set.of("CARE","STORAGE_DURATION","ATTENTION","SELL_TIMING","MARKET_COMPARISON","STORAGE_COMPARISON","REDUCE_EXPENSES","OPERATIONS","EXPENSES","INVOICES","PERFORMANCE","UNDERUSED").contains(purpose)) throw new IllegalArgumentException("Unsupported guidance request");
        if((purpose.equals("MARKET_COMPARISON")||purpose.equals("SELL_TIMING"))&&projection==null) throw new IllegalArgumentException("Calculate a Java comparison before requesting an interpretation");
        boolean[] created={
            false
        }
        ;
        long[] authenticationVersion={
            0
        }
        ;
        AISettings[] selected={
            null
        }
        ;
        Map<String,Object>[] snapshot=new Map[1];
        String job=operations.execute(actor,"V3_GUIDANCE",key,()->context(actor,type,subject,purpose,projection),()->{
            Map<String,Object> facts=context(actor,type,subject,purpose,projection);
            String data=json.writeValueAsString(facts);
            if(data.getBytes(StandardCharsets.UTF_8).length>12000) throw new IllegalArgumentException("Guidance context too large");
            selected[0]=credentials.resolve(actor);
            String fingerprint=hash(type+subject+purpose+language+data+selected[0].fingerprint());
            var cached=repository.cachedJob(actor,fingerprint,clock.instant().toString());
            if(cached!=null) return cached.get("id").toString();
            repository.abandonJobs(clock.instant().toString());
            if(usage.actorRequests(actor,clock.instant().minusSeconds(3600))>=limits.userHourly()) throw new AccountException(AccountException.Kind.RATE_LIMITED,"AI hourly request limit reached");
            boolean external=selected[0].availability().equals("CONFIGURED_NOT_VERIFIED");
            int attempts=external?selected[0].retries()+1:0,tokens=external?selected[0].reservedTokens():0;
            Instant start=inventory.today().atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant();
            var used=usage.usage(start);
            long connectionTests=credentials.connectionAttempts(start);
            if(external && (number(used,"attempts")+connectionTests+attempts>limits.globalDaily() || number(used,"tokens")+connectionTests*2256+tokens>limits.dailyTokens())) throw new AccountException(AccountException.Kind.RATE_LIMITED,"Shared AI daily usage limit reached");
            String id=id();
            repository.append("jobs",fields("id",id,"actor_id",actor,"subject_type",type,"subject_id",subject,"purpose",purpose,"language",language,"fingerprint",fingerprint,"context_json",data,"status",external?"PENDING":"UNAVAILABLE","reserved_attempts",attempts,"reserved_tokens",tokens,"created_at",clock.instant().toString(),"expires_at",clock.instant().plusSeconds(external?(long)selected[0].timeout()*(selected[0].retries()+1)+60:60).toString(),"result_json",null));
            created[0]=external;
            authenticationVersion[0]=accounts.requireActive(actor).getAuthenticationVersion();
            snapshot[0]=facts;
            return id;
        }
        ,type,subject,purpose,language,projection);
        if(!created[0]) return view(repository.job(job));
        String status;
        Map<String,Object> result=null;
        try {
            var guide=new ProductCareGuide(providers.apply(selected[0]).guide(snapshot[0],language,purpose),Set.of("CARE","STORAGE_DURATION").contains(purpose),known(snapshot[0]));
            result=fields("duration",guide.getDuration(),"items",guide.getItems(),"uncertainty",guide.getUncertainty(),"verifiedAgriculturalGuidance",false);
            status="GENERATED";
        }
        catch(ProviderFailure failure) {
            status=failure.getStatus();
        }
        catch(IllegalArgumentException failure) {
            status="INVALID_RESPONSE";
        }
        String finalStatus=status;
        Map<String,Object> output=result;
        return transactions.execute(s->{
            var current=context(actor,type,subject,purpose,projection);
            if(accounts.requireActive(actor).getAuthenticationVersion()!=authenticationVersion[0]) throw new AccountException(AccountException.Kind.UNAUTHENTICATED,"Authentication changed during guidance generation");
            String currentData=json.writeValueAsString(current);
            var pending=repository.job(job);
            boolean stale=!pending.get("fingerprint").equals(hash(type+subject+purpose+language+currentData+credentials.resolve(actor).fingerprint()));
            repository.finishJob(job,stale?"STALE_CONTEXT":finalStatus,output==null||stale?null:json.writeValueAsString(output),clock.instant().plusSeconds(selected[0].cacheSeconds()).toString());
            return view(repository.job(job));
        }
        );
    }
}
