package bd.edu.diu.stockpilot.application.owned;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.util.Checks;
import bd.edu.diu.stockpilot.service.RegistrationCosts;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;
/** Coordinates directly managed stock; existing third-party deposits/releases are separate. */
public final class OwnedInventoryService {
    public static final Set<String> CONDITIONS=Set.of("NORMAL","COLOR_CHANGED","UNUSUAL_SMELL","VISIBLE_DAMAGE","PESTS","SPOILAGE","EXCESS_MOISTURE","UNKNOWN");
    private final AccountService accounts;
    private final OwnedStorageRepository repository;
    private final CatalogRepository catalog;
    private final RecordedOperations operations;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final BookingLedger bookings;
    public OwnedInventoryService(AccountService accounts,OwnedStorageRepository repository,CatalogRepository catalog,RecordedOperations operations,TransactionTemplate transactions,Clock clock,BookingLedger bookings) {
        this.accounts=accounts;
        this.repository=repository;
        this.catalog=catalog;
        this.operations=operations;
        this.transactions=transactions;
        this.clock=clock;
        this.bookings=bookings;
    }
    public LocalDate today() {
        return clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate();
    }
    private void forbidden() {
        throw new AccountException(AccountException.Kind.FORBIDDEN,"Current owner permission required");
    }
    public void eligible(String actor) {
        var role=accounts.requireActive(actor).getUser().getRole();
        if(role!=Role.FARMER && role!=Role.TRADER && !(role==Role.WAREHOUSE_MANAGER && !repository.warehouses(actor).isEmpty())) forbidden();
    }
    public Map<String,Object> requireStock(String actor,String stock) {
        accounts.requireActive(actor);
        var row=repository.stock(Checks.id(stock));
        if(!actor.equals(row.get("owner_id"))) forbidden();
        return row;
    }
    public void requireWarehouse(String actor,String warehouse) {
        if(accounts.requireActive(actor).getUser().getRole()!=Role.WAREHOUSE_MANAGER || !repository.owns(actor,Checks.id(warehouse))) forbidden();
    }
    private Map<String,Object> requireLocation(String actor,String location) {
        eligible(actor);
        var row=repository.location(Checks.id(location));
        if(!actor.equals(row.get("owner_id"))) forbidden();
        return row;
    }
    private LocalDate past(LocalDate date) {
        if(date!=null && date.isAfter(today())) throw new IllegalArgumentException("Recorded date cannot be in the future");
        return date;
    }
    public Map<String,Object> workspace(String actor) {
        return transactions.execute(s -> {
            Role role = accounts.requireActive(actor).getUser().getRole();
            boolean operational = role == Role.WAREHOUSE_MANAGER || role == Role.WAREHOUSE_STAFF;
            return fields("warehouses", repository.warehouses(actor),
                "assignedWarehouses", operational ? repository.assignedWarehouses(actor) : List.of(), "role",role.name(),
                "ownershipModel", "Explicit ownership plus current manager assignment; managers are not owners by default");
        });
    }
    private Map<String,Object> locationView(Map<String,Object> row) {
        var result=new LinkedHashMap<>(row);
        result.put("capacityKg",row.get("capacity_grams")==null?null:decimal(quantity(row,"capacity_grams")));
        result.put("temperatureCelsius",decimal(amount(row,"temperature_centi")));
        result.put("humidityPercent",decimal(amount(row,"humidity_centi")));
        result.put("dailyExpenseBdt",decimal(amount(row,"daily_paisa")));
        return result;
    }
    public List<Map<String,Object>> locations(String actor) {
        return transactions.execute(s->{
            eligible(actor);
            List<Map<String,Object>> result=new ArrayList<>();
            for(var row:repository.locations(actor)) result.add(locationView(row));
            return result;
        }
        );
    }
    public Map<String,Object> saveLocation(String actor,String target,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"name","storageType","description","environment","capacityKg","temperatureCelsius","humidityPercent","ventilation","dailyExpenseBdt","active");
        String result=operations.execute(actor,"V3_LOCATION",key,()->eligible(actor),()->{
            if(target!=null) requireLocation(actor,target);
            String location=target==null?id():target;
            String environment=body.text("environment",40,true);
            if(!Set.of("NORMAL_ROOM","DRY","VENTILATED","REFRIGERATED","COLD","OTHER","UNKNOWN").contains(environment)) throw new IllegalArgumentException("Unknown environment");
            String type=body.text("storageType",30,true);
            if(!Set.of("HOME","STOREROOM","FARM","OTHER").contains(type)) throw new IllegalArgumentException("Unknown storage type");
            String ventilation=body.text("ventilation",20,true);
            if(!Set.of("YES","NO","UNKNOWN").contains(ventilation)) throw new IllegalArgumentException("Unknown ventilation");
            Long capacity=body.decimal("capacityKg")==null?null:grams(body.decimal("capacityKg"));
            long occupied=target==null?0:repository.locationOccupancy(target);
            if(capacity!=null && capacity<occupied || !body.flag("active") && occupied>0) throw new AccountException(AccountException.Kind.CONFLICT,"Active stock prevents this capacity/status change");
            var row=fields("id",location,"owner_id",actor,"name",body.text("name",120,true),"storage_type",type,"description",body.text("description",500,false),"environment",environment,"capacity_grams",capacity,"temperature_centi",measurement(body.decimal("temperatureCelsius"),new BigDecimal("-100"),new BigDecimal("100")),"humidity_centi",measurement(body.decimal("humidityPercent"),BigDecimal.ZERO,new BigDecimal("100")),"ventilation",ventilation,"daily_paisa",money(body.decimal("dailyExpenseBdt")),"active",body.flag("active")?1:0);
            repository.saveLocation(row,target==null);
            return location;
        }
        ,target,new TreeMap<>(input));
        return locationView(repository.location(result));
    }
    public Map<String,Object> productSummary(String actor) {
        return transactions.execute(s->{
            eligible(actor);
            var row=repository.productSummary(actor);
            return fields("remainingQuantityKg",decimal(quantity(row,"remaining_grams")),"remainingInvestmentBdt",decimal(amount(row,"investment_paisa")),"salesRevenueBdt",decimal(amount(row,"revenue_paisa")),"realizedProfitBdt",number(row,"incomplete_sales")>0?null:decimal(amount(row,"profit_paisa")),"outstandingExpensesBdt",decimal(amount(row,"outstanding_paisa")),"basis","Directly managed owned stock only; registered-warehouse customer sales remain separate");
        }
        );
    }
    public List<Map<String,Object>> stocks(String actor,int page) {
        if(page<0 || page>100000) throw new IllegalArgumentException("Invalid page");
        return transactions.execute(s->{
            eligible(actor);
            List<Map<String,Object>> result=new ArrayList<>();
            for(var row:repository.stocks(actor,page)) result.add(view(row));
            return result;
        }
        );
    }
    private Map<String,Object> view(Map<String,Object> row) {
        var result=new LinkedHashMap<>(row);
        result.put("quantityKg",quantity(row,"remaining_grams").toPlainString());
        long committed = bookings.committedGrams(row.get("id").toString(),null);
        result.put("committedQuantityKg",BigDecimal.valueOf(committed,3).toPlainString());
        result.put("availableQuantityKg",BigDecimal.valueOf(number(row,"remaining_grams")-committed,3).toPlainString());
        result.put("remainingInvestmentBdt",decimal(amount(row,"remaining_cost_paisa")));
        result.put("daysStored",ChronoUnit.DAYS.between(LocalDate.parse(row.get("stored_on").toString()),today()));
        result.put("storageContext",row.get("unit_id")==null?"PERSONAL":"OWN_COMMERCIAL");
        return result;
    }
    public Map<String,Object> stockForConversation(String actor,String stock,boolean includeCondition) {
        return transactions.execute(tx->{
            var result=view(requireStock(actor,stock));
            if(includeCondition) result.put("conditions",repository.history(stock,"conditions").stream().limit(3).toList());
            return result;
        });
    }

    public Map<String,Object> detail(String actor,String stock) {
        return transactions.execute(s->{
            var row=requireStock(actor,stock);
            var result=view(row);
            for(String kind:List.of("conditions","expenses","sales","movements")) {
                List<Map<String,Object>> history=new ArrayList<>();
                for(var entry:repository.history(stock,kind)) {
                    var record=new LinkedHashMap<>(entry);
                    for(String field:List.of("amount_paisa","revenue_paisa","allocated_cost_paisa","selling_cost_paisa","profit_paisa")) if(entry.containsKey(field)) record.put(switch(field){
                        case "amount_paisa"->"amountBdt";
                        case "revenue_paisa"->"revenueBdt";
                        case "allocated_cost_paisa"->"allocatedCostBdt";
                        case "selling_cost_paisa"->"sellingCostBdt";
                        default->"profitBdt";
                    }
                    ,decimal(amount(entry,field)));
                    if(entry.containsKey("quantity_grams"))record.put("quantityKg",decimal(quantity(entry,"quantity_grams")));
                    history.add(record);
                }
                result.put(kind,history);
            }
            var finance=repository.stockFinancials(stock);
            result.put("salesRevenueBdt",decimal(amount(finance,"revenue_paisa")));
            result.put("realizedProfitBdt",number(finance,"incomplete_sales")>0?null:decimal(amount(finance,"profit_paisa")));
            result.put("outstandingExpenseBdt",decimal(amount(finance,"outstanding_paisa")));
            result.put("costCompleteness",number(row,"costs_complete")==1&&number(finance,"incomplete_sales")==0?"RECORDED_COMPLETE":"INCOMPLETE_EXPENSES");
            var conditions=repository.history(stock,"conditions");
            result.put("attention",conditions.isEmpty()||conditions.get(0).get("condition").equals("UNKNOWN")?"CONDITION_UNKNOWN":conditions.get(0).get("condition").equals("NORMAL")?"NO_REPORTED_ISSUE":"ATTENTION_NEEDED");
            result.put("conditionIsFoodSafetyCertification",false);
            return result;
        }
        );
    }
    public Map<String,Object> register(String actor,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"productId","locationId","unitId","origin","variety","originOn","storedOn","quantityKg","acquisitionBdt","transportBdt","handlingBdt","costsComplete","condition","packaging");
        String result=operations.execute(actor,"V3_REGISTER",key,()->eligible(actor),()->{
            String product=Checks.id(body.text("productId",36,true));
            var item=catalog.product(product);
            if(!item.isActive()) throw new IllegalArgumentException("Product is inactive");
            String location=body.text("locationId",36,false),unitId=body.text("unitId",36,false);
            if((location==null)==(unitId==null)) throw new IllegalArgumentException("Choose exactly one owned storage location");
            long quantity=grams(body.decimal("quantityKg"));
            if(location!=null) {
                var place=requireLocation(actor,location);
                if(number(place,"active")!=1 || place.get("capacity_grams")!=null && Math.addExact(repository.locationOccupancy(location),quantity)>number(place,"capacity_grams")) throw new AccountException(AccountException.Kind.CONFLICT,"Personal storage unavailable or capacity exceeded");
            }
            else {
                var unit=catalog.unit(Checks.id(unitId));
                requireWarehouse(actor,unit.getWarehouseId());
                if(!unit.isActive() || !catalog.warehouse(unit.getWarehouseId()).isActive()) throw new IllegalArgumentException("Storage unit inactive");
                if(!unit.getDomain().isCompatible(item.getDomain())) throw new IllegalArgumentException("Product is incompatible with configured storage conditions");
                if(unit.getOccupiedKg().add(BigDecimal.valueOf(quantity,3)).compareTo(unit.getDomain().getCapacityKg())>0) throw new AccountException(AccountException.Kind.CONFLICT,"Storage unit capacity exceeded");
            }
            LocalDate stored=past(body.date("storedOn",true)),originOn=past(body.date("originOn",false));
            if(originOn!=null && originOn.isAfter(stored)) throw new IllegalArgumentException("Origin date must not follow storage start");
            String origin=body.text("origin",20,true);
            if(!Set.of("OWN_HARVEST","PURCHASED","OTHER").contains(origin)) throw new IllegalArgumentException("Unknown product origin");
            if(!origin.equals("OTHER") && originOn==null) throw new IllegalArgumentException("Harvest or purchase date is required");
            BigDecimal acquisitionValue=body.decimal("acquisitionBdt"), transportValue=body.decimal("transportBdt"), handlingValue=body.decimal("handlingBdt");
            var costs=new RegistrationCosts(acquisitionValue,transportValue,handlingValue);
            boolean complete=costs.confirmedComplete(body.flag("costsComplete"));
            Long acquisition=money(acquisitionValue),transport=money(transportValue),handling=money(handlingValue);
            long investment=money(costs.totalKnown());
            String stock=id();
            repository.insertStock(fields("id",stock,"owner_id",actor,"product_id",product,"location_id",location,"unit_id",unitId,"origin",origin,"variety",body.text("variety",120,false),"origin_on",originOn==null?null:originOn.toString(),"stored_on",stored.toString(),"packaging",body.text("packaging",200,false),"original_grams",quantity,"remaining_grams",quantity,"acquisition_paisa",acquisition,"remaining_cost_paisa",investment,"costs_complete",complete?1:0,"created_at",clock.instant().toString()));
            repository.append("movements",fields("id",id(),"stock_id",stock,"actor_id",actor,"kind","REGISTER","quantity_grams",quantity,"sale_id",null,"created_at",clock.instant().toString()));
            conditionRow(actor,stock,body.text("condition",40,true),null,null,null,null);
            if(transport!=null) initialExpense(actor,stock,"TRANSPORT",transport,stored);
            if(handling!=null) initialExpense(actor,stock,"HANDLING",handling,stored);
            return stock;
        }
        ,new TreeMap<>(input));
        return detail(actor,result);
    }
    private void initialExpense(String actor,String stock,String category,long amount,LocalDate date) {
        repository.append("expenses",fields("id",id(),"stock_id",stock,"actor_id",actor,"category",category,"amount_paisa",amount,"paid",1,"spent_on",date.toString(),"description","Registration expense; included once in investment","created_at",clock.instant().toString()));
    }
    private void conditionRow(String actor,String stock,String condition,String notes,BigDecimal temperature,BigDecimal humidity,LocalDate review) {
        if(!CONDITIONS.contains(condition)) throw new IllegalArgumentException("Unknown reported condition");
        if(review!=null && review.isBefore(today())) throw new IllegalArgumentException("Next inspection cannot be in the past");
        repository.append("conditions",fields("id",id(),"stock_id",stock,"actor_id",actor,"condition",condition,"notes",notes,"temperature_centi",measurement(temperature,new BigDecimal("-100"),new BigDecimal("100")),"humidity_centi",measurement(humidity,BigDecimal.ZERO,new BigDecimal("100")),"observed_at",clock.instant().toString(),"review_on",review==null?null:review.toString()));
    }
    public Map<String,Object> condition(String actor,String stock,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"condition","notes","temperatureCelsius","humidityPercent","reviewOn");
        operations.execute(actor,"V3_CONDITION",key,()->requireStock(actor,stock),()->{
            conditionRow(actor,stock,body.text("condition",40,true),body.text("notes",500,false),body.decimal("temperatureCelsius"),body.decimal("humidityPercent"),body.date("reviewOn",false));
            var row=repository.stock(stock);
            repository.updateStock(stock,number(row,"remaining_grams"),number(row,"remaining_cost_paisa"),number(row,"costs_complete")==1);
            return stock;
        }
        ,stock,new TreeMap<>(input));
        return detail(actor,stock);
    }
    public Map<String,Object> expense(String actor,String stock,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"category","amountBdt","paid","spentOn","description");
        operations.execute(actor,"V3_STOCK_EXPENSE",key,()->requireStock(actor,stock),()->{
            var row=requireStock(actor,stock);
            if(number(row,"remaining_grams")==0) throw new IllegalArgumentException("Stock is fully sold; no remaining investment to allocate");
            Long cost=money(required(body.decimal("amountBdt"),"Expense"));
            var domain=new OwnedStock(quantity(row,"remaining_grams"),amount(row,"remaining_cost_paisa"));
            domain.addExpense(BigDecimal.valueOf(cost,2));
            repository.append("expenses",fields("id",id(),"stock_id",stock,"actor_id",actor,"category",body.text("category",40,true),"amount_paisa",cost,"paid",body.flag("paid")?1:0,"spent_on",past(body.date("spentOn",true)).toString(),"description",body.text("description",500,false),"created_at",clock.instant().toString()));
            repository.updateStock(stock,number(row,"remaining_grams"),money(domain.getRemainingCost()),number(row,"costs_complete")==1);
            return stock;
        }
        ,stock,new TreeMap<>(input));
        return detail(actor,stock);
    }
    public Map<String,Object> attestCosts(String actor,String stock,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"allApplicableCostsRecorded","reason");
        operations.execute(actor,"V3_COST_ATTESTATION",key,()->requireStock(actor,stock),()->{
            var row=requireStock(actor,stock);
            body.text("reason",500,true);
            if(!body.flag("allApplicableCostsRecorded") || number(row,"remaining_grams")==0) throw new IllegalArgumentException("Explicit completeness confirmation and remaining stock are required");
            boolean acquisitionKnown=row.get("acquisition_paisa")!=null;
            for(var expense:repository.history(stock,"expenses")) if(Set.of("ACQUISITION","PRODUCTION").contains(expense.get("category"))) acquisitionKnown=true;
            if(!acquisitionKnown) throw new IllegalArgumentException("Record the attributable acquisition or production expense first");
            repository.updateStock(stock,number(row,"remaining_grams"),number(row,"remaining_cost_paisa"),true);
            return stock;
        }
        ,stock,new TreeMap<>(input));
        return detail(actor,stock);
    }
    public Map<String,Object> sell(String actor,String stock,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"quantityKg","priceBdtPerKg","transportBdt","handlingBdt","otherBdt","soldOn","buyer");
        operations.execute(actor,"V3_DIRECT_SALE",key,()->requireStock(actor,stock),()->{
            var row=requireStock(actor,stock);
            if(row.get("warehouse_id")!=null) requireWarehouse(actor,row.get("warehouse_id").toString());
            var conditions=repository.history(stock,"conditions");
            if(!conditions.isEmpty() && Set.of("SPOILAGE","UNUSUAL_SMELL","PESTS").contains(conditions.get(0).get("condition"))) throw new AccountException(AccountException.Kind.CONFLICT,"Reported condition prevents sale; obtain a fresh physical assessment");
            BigDecimal quantity=body.decimal("quantityKg"),price=required(body.decimal("priceBdtPerKg"),"Sale price");
            if(price.signum()<0 || price.compareTo(Checks.MAX_MONEY_BDT)>0) throw new IllegalArgumentException("Invalid sale price");
            var domain=new OwnedStock(quantity(row,"remaining_grams"),amount(row,"remaining_cost_paisa"));
            if (grams(quantity)>number(row,"remaining_grams")-bookings.committedGrams(stock,null)) {
                throw new AccountException(AccountException.Kind.CONFLICT,"Some stock is committed to a pending warehouse transfer");
            }
            BigDecimal allocated=domain.sell(quantity);
            BigDecimal revenue=Checks.roundedMoney(price.multiply(quantity));
            Long transport=money(body.decimal("transportBdt")),handling=money(body.decimal("handlingBdt")),other=money(body.decimal("otherBdt"));
            Long sellingCost=transport==null||handling==null||other==null?null:Math.addExact(Math.addExact(transport,handling),other);
            Long profit=number(row,"costs_complete")==1 && sellingCost!=null?new bd.edu.diu.stockpilot.domain.market.ProfitAnalysis(revenue,allocated,BigDecimal.ZERO,BigDecimal.valueOf(sellingCost,2),BigDecimal.ZERO,"Recorded complete costs for this directly managed sale").getNetProfit().movePointRight(2).longValueExact():null;
            LocalDate sold=past(body.date("soldOn",true));
            if(sold.isBefore(LocalDate.parse(row.get("stored_on").toString()))) throw new IllegalArgumentException("Sale predates storage");
            var previous=repository.history(stock,"sales");
            if(!previous.isEmpty()&&sold.isBefore(LocalDate.parse(previous.get(0).get("sold_on").toString()))) throw new IllegalArgumentException("Sales must be chronological");
            String sale=id();
            repository.append("sales",fields("id",sale,"stock_id",stock,"actor_id",actor,"quantity_grams",grams(quantity),"price_micro",price.movePointRight(6).longValueExact(),"revenue_paisa",money(revenue),"allocated_cost_paisa",money(allocated),"selling_cost_paisa",sellingCost,"profit_paisa",profit,"buyer",body.text("buyer",120,false),"sold_on",sold.toString(),"created_at",clock.instant().toString()));
            repository.updateStock(stock,gramsOrZero(domain.getRemainingKg()),money(domain.getRemainingCost()),number(row,"costs_complete")==1);
            repository.append("movements",fields("id",id(),"stock_id",stock,"actor_id",actor,"kind","SALE","quantity_grams",grams(quantity),"sale_id",sale,"created_at",clock.instant().toString()));
            return sale;
        }
        ,stock,new TreeMap<>(input));
        return detail(actor,stock);
    }
    private long gramsOrZero(BigDecimal quantity) {
        return quantity.movePointRight(3).longValueExact();
    }
}
