package bd.edu.diu.stockpilot.application.owned;
import bd.edu.diu.stockpilot.application.market.MarketApplicationService;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.Forecast;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.math.*;
import java.time.*;
import java.util.*;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;
/** Reuses Java forecasts; all proceeds, allocations and comparisons remain on the server. */
public final class OwnedAnalysisService {
    private final OwnedInventoryService inventory;
    private final OwnedStorageRepository repository;
    private final MarketRepository market;
    private final MarketApplicationService forecasts;
    private final CatalogRepository catalog;
    private final RecordedOperations operations;
    private final TransactionTemplate transactions;
    private final JsonMapper json;
    private final Clock clock;
    private final DataProvenance provenance;
    public OwnedAnalysisService(OwnedInventoryService inventory,OwnedStorageRepository repository,MarketRepository market,MarketApplicationService forecasts,CatalogRepository catalog,RecordedOperations operations,TransactionTemplate transactions,JsonMapper json,Clock clock,DemoEnvironment demo) {
        this.inventory=inventory;
        this.repository=repository;
        this.market=market;
        this.forecasts=forecasts;
        this.catalog=catalog;
        this.operations=operations;
        this.transactions=transactions;
        this.json=json;
        this.clock=clock;
        this.provenance=demo.enabled()?DataProvenance.SIMULATED:DataProvenance.ACTUAL;
    }
    private BigDecimal expense(OwnedInput body,String name) {
        Long value=money(body.decimal(name));
        return value==null?null:BigDecimal.valueOf(value,2);
    }
    private Map<String,Object> observed(String product,String marketId) {
        var rows=market.series(product,Checks.id(marketId),"WHOLESALE",provenance,inventory.today().minusDays(365),inventory.today());
        if(rows.isEmpty()) return fields("price",null,"date",null,"fresh",false);
        var last=rows.get(rows.size()-1);
        return fields("price",BigDecimal.valueOf(number(last,"price_micro_bdt"),6),"date",last.get("observed_on"),"fresh",!LocalDate.parse(last.get("observed_on").toString()).isBefore(inventory.today().minusDays(1)));
    }
    public Map<String,Object> project(String actor,String stock,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"marketId","quantityKg","horizonDays","transportBdt","handlingBdt","otherBdt","additionalStorageBdt");
        var row=inventory.requireStock(actor,stock);
        String marketId=Checks.id(body.text("marketId",36,true));
        int horizon=body.text("horizonDays",2,false)==null?7:Integer.parseInt(body.text("horizonDays",2,true));
        if(!Set.of(7,14,30).contains(horizon)) throw new IllegalArgumentException("Choose a 7, 14 or 30 day estimate");
        var command=new Forecast();
        command.setProductId(row.get("product_id").toString());
        command.setMarketId(marketId);
        command.setPriceType("WHOLESALE");
        command.setProvenance(provenance);
        command.setAlgorithm("LINEAR_REGRESSION");
        command.setCutoff(inventory.today());
        command.setWindowDays(30);
        command.setHorizonDays(horizon);
        command.setMaximumRatio(new BigDecimal("4"));
        // Stable forecast receipt prevents a retry from creating another forecast.
        var forecast=forecasts.generate(actor,command,stableKey(actor,key));
        final int days=horizon;
        String result=operations.execute(actor,"V3_PROJECTION",key,()->inventory.requireStock(actor,stock),()->{
            var current=inventory.requireStock(actor,stock);
            BigDecimal quantity=body.decimal("quantityKg");
            var domain=new OwnedStock(quantity(current,"remaining_grams"),amount(current,"remaining_cost_paisa"));
            BigDecimal allocation=domain.allocatedCost(quantity);
            var observation=observed(current.get("product_id").toString(),marketId);
            BigDecimal price=(BigDecimal)observation.get("price");
            BigDecimal transport=expense(body,"transportBdt"),handling=expense(body,"handlingBdt"),other=expense(body,"otherBdt");
            BigDecimal additional=expense(body,"additionalStorageBdt");
            String storageBasis="Explicit attributable future expense";
            if(additional==null && current.get("location_id")!=null) {
                var location=repository.location(current.get("location_id").toString());
                if(location.get("daily_paisa")!=null) {
                    additional=Checks.roundedMoney(amount(location,"daily_paisa").multiply(BigDecimal.valueOf(days)).multiply(quantity).divide(BigDecimal.valueOf(repository.locationOccupancy(location.get("id").toString()),3),8,RoundingMode.HALF_UP));
                    storageBasis="Location daily expense allocated by current occupied kilograms; constant occupancy estimate";
                }
            }
            BigDecimal futurePrice=forecast.get("predictedPriceBdtPerKg")==null?null:new BigDecimal(forecast.get("predictedPriceBdtPerKg").toString());
            BigDecimal fees=transport==null||handling==null||other==null?null:transport.add(handling).add(other);
            boolean complete=number(current,"costs_complete")==1 && fees!=null;
            BigDecimal revenue=price==null?null:Checks.roundedMoney(price.multiply(quantity)),futureRevenue=futurePrice==null?null:Checks.roundedMoney(futurePrice.multiply(quantity));
            BigDecimal nowProfit=!complete||revenue==null?null:new bd.edu.diu.stockpilot.domain.market.ProfitAnalysis(revenue,allocation,BigDecimal.ZERO,fees,BigDecimal.ZERO,"Recorded attributable costs; projected price is uncertain").getNetProfit();
            BigDecimal futureProfit=!complete||futureRevenue==null||additional==null?null:new bd.edu.diu.stockpilot.domain.market.ProfitAnalysis(futureRevenue,allocation,additional,fees,BigDecimal.ZERO,"Future expense estimate and uncertain forecast price").getNetProfit();
            var conditions=repository.history(stock,"conditions");
            boolean inspected=!conditions.isEmpty() && "NORMAL".equals(conditions.get(0).get("condition")) && !Instant.parse(conditions.get(0).get("observed_at").toString()).isBefore(clock.instant().minusSeconds(86400));
            String action=!inspected?"CHECK_CONDITION":nowProfit==null||futureProfit==null||!Boolean.TRUE.equals(observation.get("fresh"))?"INSUFFICIENT_DATA":futureProfit.compareTo(nowProfit)>0?"HOLD":"SELL_NOW";
            var resultRow=fields("kind","PROJECTION_NOT_A_SALE","stockVersion",current.get("version"),"action",action,"quantityKg",decimal(quantity),"currentPriceBdtPerKg",decimal(price),"observationDate",observation.get("date"),"marketId",marketId,"provenance",provenance.name(),"algorithm","LINEAR_REGRESSION","windowDays",30,"forecastId",forecast.get("id"),"forecastPriceBdtPerKg",decimal(futurePrice),"targetOn",inventory.today().plusDays(days).toString(),"allocatedRecordedCostBdt",decimal(allocation),"sellNowRevenueBdt",decimal(revenue),"sellNowProfitBdt",decimal(nowProfit),"sellLaterRevenueBdt",decimal(futureRevenue),"additionalStorageBdt",decimal(additional),"sellLaterProfitBdt",decimal(futureProfit),"storageExpenseBasis",storageBasis,"reasons",List.of(!inspected?"Check product condition first.":"Uses the latest recorded condition.",!complete?"Acquisition or applicable expenses are incomplete.":"Uses recorded attributable costs.","Forecast prices and future expenses are uncertain; no guaranteed profit."));
            String projection=id();
            repository.append("projections",fields("id",projection,"owner_id",actor,"stock_id",stock,"kind","SELL_TIMING","context_json",json.writeValueAsString(input),"result_json",json.writeValueAsString(resultRow),"created_at",clock.instant().toString()));
            return projection;
        }
        ,stock,new TreeMap<>(input));
        // Projection receipts are immutable, independent of completed sales.
        return projectionResult(actor,stock,result);
    }
    private String stableKey(String actor,String key) {
        return UUID.nameUUIDFromBytes((actor+"V3_FORECAST"+key).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
    private Map<String,Object> projectionResult(String actor,String stock,String id) {
        inventory.requireStock(actor,stock);
        var result=repositoryProjection(id);
        result.put("projectionId",id);
        return result;
    }
    private Map<String,Object> repositoryProjection(String id) {
        return json.readValue(repository.projection(id).get("result_json").toString(),Map.class);
    }
    public Map<String,Object> compareMarkets(String actor,String stock,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"quantityKg","markets");
        Object raw=input.get("markets");
        if(!(raw instanceof List<?> choices)||choices.size()<2||choices.size()>5) throw new IllegalArgumentException("Compare two to five markets");
        String projection=operations.execute(actor,"V3_MARKET_COMPARE",key,()->inventory.requireStock(actor,stock),()->{
            var row=inventory.requireStock(actor,stock);
            BigDecimal quantity=body.decimal("quantityKg");
            var domain=new OwnedStock(quantity(row,"remaining_grams"),amount(row,"remaining_cost_paisa"));
            BigDecimal allocation=domain.allocatedCost(quantity);
            List<Map<String,Object>> results=new ArrayList<>();
            Set<String> markets=new HashSet<>();
            boolean comparable=true;
            BigDecimal best=null;
            String bestMarket=null;
            for(Object choice:choices) {
                if(!(choice instanceof Map<?,?>)) throw new IllegalArgumentException("Invalid market costs");
                @SuppressWarnings("unchecked") var entry=new OwnedInput((Map<String,Object>)choice,"marketId","transportBdt","handlingBdt","otherBdt");
                String marketId=Checks.id(entry.text("marketId",36,true));
                if(!markets.add(marketId)) throw new IllegalArgumentException("Choose distinct markets");
                var observation=observed(row.get("product_id").toString(),marketId);
                BigDecimal price=(BigDecimal)observation.get("price");
                BigDecimal transport=expense(entry,"transportBdt"),handling=expense(entry,"handlingBdt"),other=expense(entry,"otherBdt");
                BigDecimal proceeds=price==null||transport==null||handling==null||other==null?null:Checks.roundedMoney(price.multiply(quantity)).subtract(transport).subtract(handling).subtract(other);
                if(proceeds==null || !Boolean.TRUE.equals(observation.get("fresh"))) comparable=false;
                if(proceeds!=null && (best==null||proceeds.compareTo(best)>0)) {
                    best=proceeds;
                    bestMarket=marketId;
                }
                results.add(fields("marketId",marketId,"marketName",market.market(marketId).get("name"),"priceBdtPerKg",decimal(price),"observedOn",observation.get("date"),"netProceedsBdt",decimal(proceeds),"profitBdt",number(row,"costs_complete")!=1||proceeds==null?null:decimal(proceeds.subtract(allocation)),"provenance",provenance.name()));
            }
            var result=fields("markets",results,"bestMarketId",comparable?bestMarket:null,"comparable",comparable,"basis","Current observations; transport and handling entered by user; no invented expenses");
            String id=id();
            repository.append("projections",fields("id",id,"owner_id",actor,"stock_id",stock,"kind","MARKET_COMPARISON","context_json",json.writeValueAsString(input),"result_json",json.writeValueAsString(result),"created_at",clock.instant().toString()));
            return id;
        }
        ,stock,new TreeMap<>(input));
        return projectionResult(actor,stock,projection);
    }
    public Map<String,Object> compareStorage(String actor,Map<String,Object> input,String key) {
        String result=operations.execute(actor,"V3_STORAGE_COMPARE",key,()->inventory.eligible(actor),()->{
            var comparison=calculateStorage(actor,input);
            String id=id();
            repository.append("projections",fields("id",id,"owner_id",actor,"stock_id",null,"kind","STORAGE_COMPARISON","context_json",json.writeValueAsString(input),"result_json",json.writeValueAsString(comparison),"created_at",clock.instant().toString()));
            return id;
        }
        ,new TreeMap<>(input));
        var comparison=repositoryProjection(result);
        comparison.put("projectionId",result);
        return comparison;
    }
    private Map<String,Object> calculateStorage(String actor,Map<String,Object> input) {
        inventory.eligible(actor);
        var body=new OwnedInput(input,"productId","locationId","unitId","quantityKg","days","personalTransportBdt","warehouseTransportBdt");
        var product=catalog.product(Checks.id(body.text("productId",36,true)));
        BigDecimal quantity=body.decimal("quantityKg");
        grams(quantity);
        int days=Integer.parseInt(body.text("days",4,true));
        if(days<1||days>365) throw new IllegalArgumentException("Compare 1 to 365 days");
        var location=repository.location(Checks.id(body.text("locationId",36,true)));
        if(!actor.equals(location.get("owner_id"))) throw new bd.edu.diu.stockpilot.application.account.AccountException(bd.edu.diu.stockpilot.application.account.AccountException.Kind.FORBIDDEN,"Own location required");
        var unit=catalog.unit(Checks.id(body.text("unitId",36,true)));
        if(!unit.isActive() || unit.getWarehouseId()==null || !catalog.warehouse(unit.getWarehouseId()).isActive()) throw new IllegalArgumentException("Choose an active registered storage unit");
        BigDecimal personal=amount(location,"daily_paisa"),personalTransport=expense(body,"personalTransportBdt"),warehouseTransport=expense(body,"warehouseTransportBdt");
        BigDecimal personalCost=personal==null||personalTransport==null?null:Checks.roundedMoney(personal.multiply(BigDecimal.valueOf(days)).add(personalTransport));
        var rates=catalog.rates(unit.getDomain().getId());
        bd.edu.diu.stockpilot.domain.billing.StorageRate selected=null;
        for(var rate:rates) if(!rate.getEffectiveFrom().isAfter(clock.instant())&&(selected==null||rate.getEffectiveFrom().isAfter(selected.getEffectiveFrom()))) selected=rate;
        BigDecimal charge=null;
        if(selected!=null && warehouseTransport!=null) charge=new bd.edu.diu.stockpilot.service.BillingService().calculateCharge(unit.getDomain(),selected,quantity,clock.instant(),clock.instant().plusSeconds(days*86400L)).add(warehouseTransport);
        return fields("personalEstimateBdt",decimal(personalCost),"warehouseStorageAndTransportEstimateBdt",decimal(charge),"personalCapacityKnown",location.get("capacity_grams")!=null,"personalCapacityAvailable",location.get("capacity_grams")==null?null:number(location,"active")==1&&quantity.add(BigDecimal.valueOf(repository.locationOccupancy(location.get("id").toString()),3)).compareTo(BigDecimal.valueOf(number(location,"capacity_grams"),3))<=0,"warehouseCapacityAvailable",unit.isActive()&&quantity.add(unit.getOccupiedKg()).compareTo(unit.getDomain().getCapacityKg())<=0,"warehouseCompatible",unit.getDomain().isCompatible(product.getDomain()),"personalEnvironment",location.get("environment"),"limitations",List.of("Personal estimate assumes exclusive use of location daily expense; shared allocation is unknown.","Warehouse estimate excludes unquoted handling and other charges; inspect actual conditions. No storage guarantees food safety."));
    }
}
