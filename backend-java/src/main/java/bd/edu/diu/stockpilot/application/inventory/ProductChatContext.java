package bd.edu.diu.stockpilot.application.inventory;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.owned.OwnedInventoryService;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import bd.edu.diu.stockpilot.service.ProductConversation.Focus;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import static bd.edu.diu.stockpilot.service.ProductConversation.data;
import static bd.edu.diu.stockpilot.service.ProductConversation.str;

/** Assembles an allowlisted snapshot; raw rows and private notes stay inside the application. */
public final class ProductChatContext implements ProductConversation.ContextLoader {
    private final OwnedInventoryService owned;
    private final OwnedStorageRepository ownedRows;
    private final IntakeService intake;
    private final ProductOverviewService overview;
    private final CatalogRepository catalog;
    private final StorageOperationsRepository storage;
    private final BookingLedger bookings;
    private final MarketRepository markets;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public ProductChatContext(OwnedInventoryService owned,OwnedStorageRepository ownedRows,IntakeService intake,
        ProductOverviewService overview,CatalogRepository catalog,StorageOperationsRepository storage,BookingLedger bookings,
        MarketRepository markets,JdbcTemplate jdbc,TransactionTemplate transactions,Clock clock) {
        this.owned=owned;this.ownedRows=ownedRows;this.intake=intake;this.overview=overview;this.catalog=catalog;
        this.storage=storage;this.bookings=bookings;this.markets=markets;this.jdbc=jdbc;this.transactions=transactions;this.clock=clock;
    }

    @Override public ProductConversation.Context load(String actor,String type,String stock,String market,Focus focus) {
        try { return transactions.execute(tx->build(actor,type,stock,market,focus)); }
        catch (AccountException issue) { throw issue; }
        catch (RuntimeException error) {
            java.util.logging.Logger.getLogger("StockPilot").warning("Product chat context: "+error.getClass().getSimpleName());
            throw new InputProblem("CHAT_CONTEXT_FAILED",Map.of());
        }
    }

    private ProductConversation.Context build(String actor,String type,String stock,String market,Focus focus) {
        Map<String,Object> facts=new LinkedHashMap<>(), condition=new LinkedHashMap<>(), room=new LinkedHashMap<>();
        Map<String,Object> markers=new LinkedHashMap<>();
        String product;
        Map<String,Object> warehouseSales=Map.of();
        if ("OWNED".equals(type)) {
            var row=focus.needsFinances()?owned.detail(actor,stock):owned.stockForConversation(actor,stock,focus!=Focus.INVENTORY);
            product=str(row.get("product_id"));
            facts.putAll(pick(row,"variety","origin","origin_on","stored_on","daysStored","quantityKg","packaging"));
            facts.put("initialQuantityKg",kg(row.get("original_grams")));
            facts.put("completeCosts", ((Number)row.get("costs_complete")).intValue()==1);
            markers.put("version",row.get("version"));
            List<Map<String,Object>> observations=list(row.get("conditions"));
            condition.put("observations",measurements(observations,false));
            condition.put("condition",observations.isEmpty()?"UNKNOWN":observations.get(0).get("condition"));
            if (row.get("location_id")!=null) {
                var location=ownedRows.location(str(row.get("location_id")));
                room.putAll(pick(location,"name","storage_type","environment","ventilation"));
                markers.put("storageRevision",location.get("version"));
            } else if (row.get("unit_id")!=null) {
                var unit=catalog.unit(str(row.get("unit_id")));
                room.putAll(data("name",unit.getCode(),"storage_type",unit.getDomain().getStorageType().name()));
            }
            if(focus.needsFinances()) {
                facts.put("expenses",list(row.get("expenses")).stream().limit(12)
                    .map(item->pick(item,"category","amountBdt","paid","spent_on")).toList());
                facts.put("sales",list(row.get("sales")).stream().limit(4)
                    .map(item->pick(item,"quantityKg","revenueBdt","profitBdt","sold_on")).toList());
            }
        } else {
            var batch=intake.batch(actor,stock);
            var request=intake.request(actor,batch.getRequestId());
            if(!actor.equals(request.getOwnerId())) throw new AccountException(AccountException.Kind.NOT_FOUND,"Owned product not found");
            product=request.getProductId();
            facts.putAll(data("quantityKg",batch.getRemainingKg().toPlainString(),"initialQuantityKg",batch.getOriginalKg().toPlainString(),
                "stored_on",batch.getDepositedAt().toString(),"origin_on",request.getHarvestOn()));
            markers.put("version",batch.getVersion());
            var quality=storage.quality(stock);
            condition.put("observations",measurements(quality,true));
            condition.put("condition",quality.isEmpty()? "UNKNOWN":quality.get(0).get("condition"));
            var unit=catalog.unit(batch.getUnitId()).getDomain();
            var rate=intake.snapshot(actor,batch);
            room.putAll(data("name",catalog.warehouse(request.getWarehouseId()).getDomain().getName(),"storage_type",unit.getStorageType().name(),
                "rateBdt",unit.effectiveRate(rate).toPlainString(),"period",rate.getPeriod().name()));
            if(batch.getRemainingKg().signum()>0) {
                Instant start=clock.instant();
                room.put("extra30DaysBdt",new BillingService().calculateCharge(unit,rate,batch.getRemainingKg(),start,start.plus(Duration.ofDays(30))).toPlainString());
            }
            var plan=bookings.plan(batch.getRequestId());
            room.putAll(pick(plan,"phase","collectionOn","packaging"));
            room.putAll(pick(ProductConversation.map(plan.get("terms")),"durationDays"));
            var extension=pick(ProductConversation.map(plan.get("extension")),"status","additionalDays","collectionOn");
            if(!extension.isEmpty())room.put("extension",extension);
            markers.put("collection",room.get("collectionOn"));
            boolean complete=!Boolean.FALSE.equals(plan.get("costsComplete"));
            facts.put("completeCosts",complete);
            if(focus.needsFinances()) {
                var totals=jdbc.queryForMap("""
                    SELECT SUM(s.revenue_paisa) AS revenue,
                           SUM(s.revenue_paisa-s.transport_paisa-s.other_cost_paisa-s.initial_cost_paisa-s.storage_cost_paisa) AS profit
                    FROM sales_transactions s JOIN stock_releases r ON r.id=s.release_id WHERE r.batch_id=?
                    """,stock);
                warehouseSales=data("realizedSalesBdt",money(totals.get("revenue")),"realizedProfitBdt",complete?money(totals.get("profit")):null);
                facts.put("sales",jdbc.queryForList("""
                    SELECT s.quantity_grams,s.revenue_paisa,s.sold_at,
                           s.revenue_paisa-s.transport_paisa-s.other_cost_paisa-s.initial_cost_paisa-s.storage_cost_paisa AS profit
                    FROM sales_transactions s JOIN stock_releases r ON r.id=s.release_id WHERE r.batch_id=?
                    ORDER BY s.sold_at DESC,s.id LIMIT 4
                    """,stock).stream().map(sale->data("quantityKg",kg(sale.get("quantity_grams")),"revenueBdt",money(sale.get("revenue_paisa")),
                        "profitBdt",complete?money(sale.get("profit")):null,"sold_on",sale.get("sold_at"))).toList());
            }
        }

        var aliases=new LinkedHashMap<String,List<String>>();
        for(var row:jdbc.queryForList("""
            SELECT id,name FROM products ORDER BY name LIMIT 1000
            """)) aliases.put(str(row.get("id")),new ArrayList<>(List.of(str(row.get("name")))));
        var labels=jdbc.queryForMap("SELECT p.name,c.name AS category FROM products p JOIN product_categories c ON c.id=p.category_id WHERE p.id=?",product);
        for (var row:jdbc.queryForList("SELECT record_id,name_en,name_bn FROM catalog_localizations WHERE kind='product' AND active=1 LIMIT 1000")) {
            var names=aliases.get(str(row.get("record_id")));
            if(names!=null) for(String key:List.of("name_en","name_bn")) if(!str(row.get(key)).isBlank()) names.add(str(row.get(key)));
        }
        facts.put("product",labels.get("name"));
        facts.put("category",labels.get("category"));
        facts.put("condition",condition.get("condition"));
        facts.put("inspection",condition);
        facts.put("storage",room);
        var financial=focus.needsPrices()?overview.overview(actor,type,stock,market):new LinkedHashMap<String,Object>();
        financial.putAll(warehouseSales);
        facts.put("financial",financial);
        var marketCard=market.isBlank() || !(focus==Focus.MARKET || focus==Focus.OVERVIEW)?new LinkedHashMap<String,Object>():marketCard(product,market,financial,new BigDecimal(str(facts.get("quantityKg"))));
        facts.put("market",marketCard);
        if(focus.needsPrices()) markers.put("market",pick(financial,"priceSource","priceObservedOn","priceBdtPerKg"));
        if(focus!=Focus.INVENTORY) markers.put("condition",condition);
        markers.put("quantity",facts.get("quantityKg"));
        if(focus.needsFinances()) markers.put("costs",pick(financial,"acquisitionBdt","recordedOperatingCostBdt","realizedSalesBdt","realizedProfitBdt"));
        markers.put("costsComplete",facts.get("completeCosts"));
        return new ProductConversation.Context(facts,data("VALUE",financial,"STORAGE",room,"CONDITION",condition,"MARKET",marketCard),
            product,aliases,markers);
    }

    private Map<String,Object> marketCard(String product,String market,Map<String,Object> financial,BigDecimal quantity) {
        var card=pick(financial,"priceBdtPerKg","priceObservedOn","priceSource");
        if(card.isEmpty()) return card;
        var location=markets.market(market);
        card.put("market",location.get("name"));
        card.put("priceType","WHOLESALE");
        var provenance=DataProvenance.valueOf(str(card.get("priceSource")));
        LocalDate observed=LocalDate.parse(str(card.get("priceObservedOn")));
        var recent=markets.series(product,market,"WHOLESALE",provenance,observed.minusDays(30),observed);
        if(!recent.isEmpty()) {
            var row=recent.get(recent.size()-1);
            card.putAll(pick(row,"source","verified","verification"));
            if(recent.size()>1) card.put("earlierPriceBdtPerKg",BigDecimal.valueOf(((Number)recent.get(0).get("price_micro_bdt")).longValue(),6).toPlainString());
        }
        List<Map<String,Object>> comparisons=new ArrayList<>();
        for(var candidate:markets.markets(null,0,10)) {
            String other=str(candidate.get("id"));
            if(other.equals(market) || "0".equals(str(candidate.get("active"))) || Boolean.FALSE.equals(candidate.get("active")))continue;
            var observations=markets.series(product,other,"WHOLESALE",provenance,observed.minusDays(7),observed);
            if(observations.isEmpty())continue;
            var latest=observations.get(observations.size()-1);
            var price=BigDecimal.valueOf(((Number)latest.get("price_micro_bdt")).longValue(),6);
            comparisons.add(data("market",candidate.get("name"),"observedOn",latest.get("observed_on"),"priceBdtPerKg",price,
                "grossBdt",StockValuation.estimate(quantity,price,null).get("estimatedValueBdt")));
            if(comparisons.size()==2)break;
        }
        card.put("comparisons",comparisons);
        var forecasts=markets.forecasts(product,market,"WHOLESALE",provenance,0,4);
        var current=LocalDate.now(clock.withZone(BookingTerms.DHAKA)).toString();
        for(var forecast:forecasts) {
            if(str(forecast.get("target_on")).compareTo(current)<0)continue;
            var estimate=pick(forecast,"target_on","algorithm","cutoff_on");
            if (forecast.get("price_micro_bdt") instanceof Number n) estimate.put("priceBdtPerKg",BigDecimal.valueOf(n.longValue(),6));
            card.put("forecast",estimate);
            break;
        }
        return card;
    }

    private static Map<String,Object> pick(Map<String,Object> row,String... keys) {
        Map<String,Object> result=new LinkedHashMap<>();
        for(String key:keys) if(row.get(key)!=null) result.put(key,row.get(key));
        return result;
    }
    private static List<Map<String,Object>> measurements(List<Map<String,Object>> rows,boolean batch) {
        return rows.stream().limit(3).map(row->data("condition",row.get("condition"),
            "date",row.get(batch?"inspected_at":"observed_at"),"temperatureC",centi(row.get(batch?"temperature_centi_c":"temperature_centi")),
            "humidityPercent",centi(row.get("humidity_centi")),"remainingShelfDays",row.get("remaining_shelf_days"),
            "damagedKg",kg(row.get("observed_damaged_grams")))).toList();
    }
    private static Object money(Object value){return value instanceof Number n?BigDecimal.valueOf(n.longValue(),2):null;}
    private static Object centi(Object value){return value instanceof Number n?BigDecimal.valueOf(n.longValue(),2):null;}
    private static Object kg(Object value){return value instanceof Number n?BigDecimal.valueOf(n.longValue(),3):null;}
    @SuppressWarnings("unchecked")
    private static List<Map<String,Object>> list(Object value){return value instanceof List<?>?(List<Map<String,Object>>)value:List.of();}

}
