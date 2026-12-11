package bd.edu.diu.stockpilot.application.market;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.Projection;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.operations.BatchDomainLoader;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.*;
import java.time.*;
import java.util.*;

/** Read-only scenarios reuse actual remaining cost pools and pinned-rate billing. */
public final class InventoryProfitProjectionService {
    private final AccountService accounts;
    private final IntakeService intake;
    private final CatalogRepository catalog;
    private final MarketRepository markets;
    private final StorageOperationsRepository storage;
    private final ReleaseSalesRepository sales;
    private final BatchDomainLoader loader;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final boolean simulatedDemo;
    public InventoryProfitProjectionService(AccountService accounts,IntakeService intake,CatalogRepository catalog,MarketRepository markets,
            StorageOperationsRepository storage,ReleaseSalesRepository sales,BatchDomainLoader loader,TransactionTemplate transactions,Clock clock) {
        this(accounts,intake,catalog,markets,storage,sales,loader,transactions,clock,false);
    }
    public InventoryProfitProjectionService(AccountService accounts,IntakeService intake,CatalogRepository catalog,MarketRepository markets,
            StorageOperationsRepository storage,ReleaseSalesRepository sales,BatchDomainLoader loader,TransactionTemplate transactions,Clock clock,boolean simulatedDemo) {
        this.simulatedDemo=simulatedDemo;
        this.accounts=accounts; this.intake=intake; this.catalog=catalog; this.markets=markets; this.storage=storage; this.sales=sales; this.loader=loader; this.transactions=transactions; this.clock=clock;
    }
    private Map<String,Object> incomplete(List<String> reasons) { return Map.of("status","INCOMPLETE_ANALYSIS","reasons",reasons,"kind","ESTIMATED_POTENTIAL_PROFIT","saleExecuted",false); }
    private Map<String,Object> scenario(ProfitAnalysis profit) {
        return Map.of("revenueBdt",profit.getRevenue().toPlainString(),"initialCostBdt",profit.getInitialCost().toPlainString(),"storageCostBdt",profit.getStorageCost().toPlainString(),
                "transportBdt",profit.getTransportCost().toPlainString(),"handlingAndOtherBdt",profit.getOtherCost().toPlainString(),"totalCostBdt",profit.getTotalCost().toPlainString(),"potentialProfitBdt",profit.getNetProfit().toPlainString());
    }
    public Map<String,Object> project(String actor,String batchId,Projection body) {
        return project(actor,batchId,body,clock.instant());
    }
    /** Freeze elapsed billing at the advisor snapshot; authorization and freshness remain current. */
    public Map<String,Object> project(String actor,String batchId,Projection body,Instant financialAsOf) {
        if(financialAsOf==null || financialAsOf.isAfter(clock.instant())) { throw new IllegalArgumentException("Invalid financial snapshot time"); }
        return transactions.execute(s->{
            User user=accounts.requireActive(actor).getUser(); var stored=intake.batch(actor,Checks.id(batchId)); var request=intake.request(actor,stored.getRequestId());
            if (!(user instanceof Customer && actor.equals(request.getOwnerId())) && !(user instanceof WarehouseManager && catalog.assigned(request.getWarehouseId(),actor))) {
                throw new AccountException(AccountException.Kind.NOT_FOUND,"Private financial resource not found");
            }
            var forecast=markets.forecast(Checks.id(body.getForecastId())); List<String> reasons=new ArrayList<>();
            if (!request.getProductId().equals(forecast.get("product_id"))) { throw new IllegalArgumentException("Forecast product does not match batch"); }
            if (!(simulatedDemo?"SIMULATED":"ACTUAL").equals(forecast.get("provenance"))) { reasons.add("SIMULATED_INPUTS_NOT_ELIGIBLE_FOR_ACTUAL_INVENTORY_PROJECTION"); }
            for (var row:markets.forecastInputs(body.getForecastId())) { if (!"ACTIVE".equals(row.get("status"))) { reasons.add("FORECAST_INPUT_RETRACTED"); break; } }
            if (body.getTransportBdt()==null || body.getHandlingBdt()==null || body.getOtherCostBdt()==null) { reasons.add("EXPLICIT_APPLICABLE_COSTS_REQUIRED_INCLUDING_ZERO"); }
            if (body.getMaxQualityAgeHours()==null || body.getMaxMarketAgeDays()==null) { reasons.add("EXPLICIT_FRESHNESS_LIMITS_REQUIRED"); }
            else if (body.getMaxQualityAgeHours()<1 || body.getMaxQualityAgeHours()>168 || body.getMaxMarketAgeDays()<0 || body.getMaxMarketAgeDays()>30) { throw new IllegalArgumentException("Quality age1..168hours; market age0..30days"); }
            LocalDate today=clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate(),target=LocalDate.parse(forecast.get("target_on").toString());
            LocalDate cutoff=LocalDate.parse(forecast.get("cutoff_on").toString());
            if (!target.isAfter(today)) { reasons.add("FUTURE_TARGET_REQUIRED"); }
            if (body.getMaxMarketAgeDays()!=null && cutoff.plusDays(body.getMaxMarketAgeDays()).isBefore(today)) { reasons.add("FORECAST_INPUT_STALE"); }
            if (stored.getRemainingKg().signum()==0) { reasons.add("NO_REMAINING_INVENTORY"); }
            if (target.isAfter(stored.getExpiresOn())) { reasons.add("TARGET_BEYOND_CONFIGURED_BATCH_EXPIRY"); }
            var quality=storage.quality(batchId);
            if (quality.isEmpty()) { reasons.add("QUALITY_INFORMATION_MISSING"); }
            else {
                var latest=quality.get(0); Instant inspected=Instant.parse(latest.get("inspected_at").toString());
                if (body.getMaxQualityAgeHours()!=null && inspected.plus(Duration.ofHours(body.getMaxQualityAgeHours())).isBefore(clock.instant())) { reasons.add("QUALITY_INFORMATION_STALE"); }
                if (!"GOOD".equals(latest.get("condition")) || ((Number)latest.get("observed_damaged_grams")).longValue()>0) { reasons.add("QUALITY_OR_DAMAGE_REQUIRES_UNDEFINED_LOSS_MODEL"); }
                if (inspected.atZone(ZoneId.of("Asia/Dhaka")).toLocalDate().plusDays(((Number)latest.get("remaining_shelf_days")).intValue()).isBefore(target)) { reasons.add("TARGET_BEYOND_INSPECTED_REMAINING_SHELF_LIFE"); }
                if (latest.get("review_on")!=null && !LocalDate.parse(latest.get("review_on").toString()).isAfter(today)) { reasons.add("QUALITY_REVIEW_DUE"); }
                BigDecimal temperature=BigDecimal.valueOf(((Number)latest.get("temperature_centi_c")).longValue(),2);
                var conditions=catalog.product(request.getProductId()).getDomain().getRequirements();
                if (temperature.compareTo(conditions.getMinimumCelsius())<0 || temperature.compareTo(conditions.getMaximumCelsius())>0) { reasons.add("OBSERVED_ENVIRONMENT_OUTSIDE_CONFIGURED_REQUIREMENTS"); }
            }
            if (sales.unallocatedFees(request.getOwnerId(),request.getWarehouseId()).signum()>0) { reasons.add("ISSUED_OWNER_HANDLING_FEE_ALLOCATION_UNRESOLVED"); }
            var current=markets.series(request.getProductId(),forecast.get("market_id").toString(),forecast.get("price_type").toString(),simulatedDemo?DataProvenance.SIMULATED:DataProvenance.ACTUAL,today.minusDays(30),today);
            if (current.isEmpty()) { reasons.add("CURRENT_OBSERVATION_MISSING"); }
            else if (body.getMaxMarketAgeDays()!=null && LocalDate.parse(current.get(current.size()-1).get("observed_on").toString()).plusDays(body.getMaxMarketAgeDays()).isBefore(today)) { reasons.add("CURRENT_OBSERVATION_STALE"); }
            if (!reasons.isEmpty()) { return incomplete(reasons); }
            BigDecimal transport=Checks.money(body.getTransportBdt()),handling=Checks.money(body.getHandlingBdt()),other=Checks.money(body.getOtherCostBdt());
            var batch=loader.batch(batchId).getBatch(); var billing=new BillingService();
            BigDecimal nowStorage=Checks.money(batch.getRemainingStorageCost().add(billing.estimate(batch,financialAsOf)));
            BigDecimal currentPrice=BigDecimal.valueOf(((Number)current.get(current.size()-1).get("price_micro_bdt")).longValue(),6);
            BigDecimal futurePrice=BigDecimal.valueOf(((Number)forecast.get("price_micro_bdt")).longValue(),6);
            // Existing forecast-based profit behavior owns target timing and lifetime-rate expense.
            var prediction=new PriceForecast(request.getProductId(),forecast.get("market_id").toString(),cutoff,target,futurePrice,simulatedDemo?DataProvenance.SIMULATED:DataProvenance.ACTUAL,forecast.get("algorithm").toString());
            var base=new ProfitAnalysisService(billing).analyze(batch,prediction,transport);
            var future=new ProfitAnalysis(base.getRevenue(),base.getInitialCost(),base.getStorageCost(),transport,Checks.money(handling.add(other)),"Provided handling/other; no assumed shrinkage; potential scenario");
            var now=new ProfitAnalysis(Checks.roundedMoney(batch.getRemainingKg().multiply(currentPrice)),batch.getRemainingInitialCost(),nowStorage,transport,Checks.money(handling.add(other)),"Observed price; caller supplied applicable expenses; potential only");
            Map<String,Object> out=new LinkedHashMap<>(); out.put("status","CALCULATED_UNVERIFIED_PENDING_PHASE12"); out.put("kind","ESTIMATED_POTENTIAL_PROFIT"); out.put("batchId",batchId); out.put("forecastId",body.getForecastId()); out.put("currency","BDT");
            out.put("remainingKg",batch.getRemainingKg().toPlainString()); out.put("observedOn",current.get(current.size()-1).get("observed_on")); out.put("currentObservedPriceBdtPerKg",currentPrice.toPlainString()); out.put("forecastPriceBdtPerKg",futurePrice.toPlainString()); out.put("targetDate",target);
            out.put("currentSale",scenario(now)); out.put("futureSale",scenario(future)); out.put("existingAccruedStorageBdt",nowStorage.toPlainString()); out.put("additionalFutureStorageBdt",future.getStorageCost().subtract(nowStorage).toPlainString());
            out.put("handlingBdt",handling.toPlainString()); out.put("otherCostBdt",other.toPlainString()); out.put("qualityInspectionId",quality.get(0).get("id")); out.put("saleExecuted",false); out.put("syntheticDemo",simulatedDemo); out.put("assumptions","Same explicitly supplied expenses in both scenarios; configured shelf life, no shrinkage model; no guaranteed outcome"); return out;
        });
    }
}
