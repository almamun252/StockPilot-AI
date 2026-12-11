package bd.edu.diu.stockpilot.application.owned;
import bd.edu.diu.stockpilot.repository.OwnedStorageRepository;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;
/** Explicit bounded evaluation runs only while the local application is online. */
public final class OwnedAlertsService {
    private final OwnedInventoryService inventory;
    private final WarehouseBusinessService business;
    private final OwnedStorageRepository repository;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final bd.edu.diu.stockpilot.repository.MarketRepository markets;
    private final bd.edu.diu.stockpilot.domain.enums.DataProvenance provenance;
    private final tools.jackson.databind.json.JsonMapper json;
    public OwnedAlertsService(OwnedInventoryService inventory,WarehouseBusinessService business,OwnedStorageRepository repository,TransactionTemplate transactions,Clock clock,bd.edu.diu.stockpilot.repository.MarketRepository markets,bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment demo,tools.jackson.databind.json.JsonMapper json) {
        this.inventory=inventory;
        this.business=business;
        this.repository=repository;
        this.transactions=transactions;
        this.clock=clock;
        this.markets=markets;
        this.provenance=demo.enabled()?bd.edu.diu.stockpilot.domain.enums.DataProvenance.SIMULATED:bd.edu.diu.stockpilot.domain.enums.DataProvenance.ACTUAL;
        this.json=json;
    }
    private void alert(String actor,String subject,String kind,String text) {
        repository.append("notifications",fields("id",id(),"owner_id",actor,"subject_id",subject,"kind",kind,"message",text,"created_at",clock.instant().toString()));
    }
    public List<Map<String,Object>> evaluate(String actor) {
        return transactions.execute(s->{
            inventory.eligible(actor);
            for(int page=0;
            page<5;
            page++) {
                var stocks=repository.stocks(actor,page);
                for(var row:stocks) if(number(row,"remaining_grams")>0) {
                    String stock=row.get("id").toString();
                    var observations=repository.history(stock,"conditions");
                    if(observations.isEmpty()||!"NORMAL".equals(observations.get(0).get("condition"))) alert(actor,stock,"CONDITION_CONCERN","Check the latest reported product condition.");
                    if(!observations.isEmpty() && observations.get(0).get("review_on")!=null && !LocalDate.parse(observations.get(0).get("review_on").toString()).isAfter(inventory.today())) alert(actor,stock,"INSPECTION_DUE_"+observations.get(0).get("review_on"),"A recorded inspection date is due.");
                    var projection=repository.latestProjection(stock);
                    if(projection!=null) {
                        var result=json.readTree(projection.get("result_json").toString());
                        if(result.path("stockVersion").asLong(-1)==number(row,"version") && "SELL_NOW".equals(result.path("action").asText()) && result.path("observationDate").asText().equals(inventory.today().toString())) alert(actor,stock,"SELLING_REVIEW_"+projection.get("id"),"A current Java comparison suggests reviewing selling now. This does not execute a sale.");
                    }
                    for(var guide:repository.jobs(actor,"OWNED",stock)) if("GENERATED".equals(guide.get("status"))) {
                        var context=json.readTree(guide.get("context_json").toString());
                        if(context.path("stockVersion").asLong(-1)!=number(row,"version")) alert(actor,stock,"CARE_REVIEW_"+row.get("version"),"Product context changed since the saved care guidance. Refresh only when you choose.");
                        break;
                    }
                    for(var market:markets.markets(null,0,100)) {
                        var prices=markets.series(row.get("product_id").toString(),market.get("id").toString(),"WHOLESALE",provenance,inventory.today().minusDays(7),inventory.today());
                        if(prices.size()<2) continue;
                        var current=prices.get(prices.size()-1);
                        var previous=prices.get(prices.size()-2);
                        if(!current.get("observed_on").equals(inventory.today().toString())) continue;
                        BigDecimal before=BigDecimal.valueOf(number(previous,"price_micro_bdt"));
                        BigDecimal after=BigDecimal.valueOf(number(current,"price_micro_bdt"));
                        if(before.signum()>0 && after.subtract(before).abs().multiply(new BigDecimal("100")).compareTo(before.multiply(new BigDecimal("10")))>=0) alert(actor,stock,"MARKET_CHANGE_"+market.get("id")+"_"+current.get("observed_on"),"Available market observations changed by at least 10%. Review price dates and transport costs.");
                    }
                }
                if(stocks.size()<20) break;
            }
            for(var warehouse:repository.warehouses(actor)) {
                String warehouseId=warehouse.get("id").toString();
                var summary=business.summary(actor,warehouseId);
                if(new BigDecimal(summary.get("recordedCashOperatingResultBdt").toString()).signum()<0) alert(actor,warehouseId,"RECORDED_EXPENSE_CONCERN","Recorded paid warehouse expenses exceed received storage payments.");
                if(new BigDecimal(summary.get("outstandingReceivablesBdt").toString()).signum()>0) alert(actor,warehouseId,"OUTSTANDING_BILLS","Issued warehouse invoices have outstanding payments.");
                @SuppressWarnings("unchecked") var units=(List<Map<String,Object>>)summary.get("units");
                for(var unit:units) if(new BigDecimal(unit.get("occupiedKg").toString()).compareTo(new BigDecimal(unit.get("capacityKg").toString()).multiply(new BigDecimal("0.90")))>=0) alert(actor,unit.get("id").toString(),"CAPACITY_CONCERN","A storage unit is at least 90% occupied.");
            }
            return repository.notifications(actor);
        }
        );
    }
}
