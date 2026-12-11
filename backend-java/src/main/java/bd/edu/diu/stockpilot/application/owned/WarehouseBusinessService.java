package bd.edu.diu.stockpilot.application.owned;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.math.BigDecimal;
import java.util.*;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;
/** Ownership is an explicit capability on an assigned manager account, not a new login role. */
public final class WarehouseBusinessService {
    private final AccountService accounts;
    private final OwnedInventoryService inventory;
    private final OwnedStorageRepository repository;
    private final CatalogRepository catalog;
    private final RecordedOperations operations;
    private final TransactionTemplate transactions;
    private final Clock clock;
    public WarehouseBusinessService(AccountService accounts,OwnedInventoryService inventory,OwnedStorageRepository repository,CatalogRepository catalog,RecordedOperations operations,TransactionTemplate transactions,Clock clock) {
        this.accounts=accounts;
        this.inventory=inventory;
        this.repository=repository;
        this.catalog=catalog;
        this.operations=operations;
        this.transactions=transactions;
        this.clock=clock;
    }
    public Map<String,Object> grant(String admin,String warehouse,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"ownerId");
        String owner=body.text("ownerId",36,true);
        operations.execute(admin,"V3_WAREHOUSE_OWNERSHIP",key,()->{
            if(accounts.requireActive(admin).getUser().getRole()!=Role.SYSTEM_ADMIN) throw new AccountException(AccountException.Kind.FORBIDDEN,"Administrator required");
        }
        ,()->{
            if(accounts.requireActive(owner).getUser().getRole()!=Role.WAREHOUSE_MANAGER || !catalog.assigned(warehouse,owner)) throw new IllegalArgumentException("Choose a currently assigned active manager as the explicit business owner");
            repository.grant(warehouse,owner,admin,clock.instant().toString());
            return warehouse;
        }
        ,warehouse,owner);
        return fields("warehouseId",warehouse,"ownerId",owner);
    }
    public Map<String,Object> summary(String actor,String warehouse) {
        return transactions.execute(s->{
            inventory.requireWarehouse(actor,warehouse);
            var row=repository.warehouseSummary(warehouse);
            BigDecimal invoiced=amount(row,"invoiced_paisa"),received=amount(row,"received_paisa"),expenses=amount(row,"expense_paisa");
            List<Map<String,Object>> expenseViews=new ArrayList<>();
            for(var expense:repository.warehouseExpenses(warehouse)) {
                var view=new LinkedHashMap<>(expense);
                view.put("amountBdt",decimal(amount(expense,"amount_paisa")));
                expenseViews.add(view);
            }
            var result=fields("warehouseId",warehouse,"invoicedStorageRevenueBdt",decimal(invoiced),"receivedStoragePaymentsBdt",decimal(received),"outstandingReceivablesBdt",decimal(invoiced.subtract(received)),"recordedOperatingExpensesBdt",decimal(expenses),"recordedCashOperatingResultBdt",decimal(received.subtract(expenses)),"basis","CASH_RECEIPTS_MINUS_RECORDED_PAID_OPERATING_EXPENSES","expenseCompleteness","NOT_CERTIFIED_COMPLETE","limitations","Recorded cash result is not complete business profit. Customer product sales and owner product sales are excluded.","expenses",expenseViews);
            result.put("submittedRequests",row.get("submittedRequests"));
            result.put("approvedReceiving",row.get("approvedReceiving"));
            result.put("recordedConditionConcerns",row.get("recordedConditionConcerns"));
            var filter=new bd.edu.diu.stockpilot.application.catalog.CatalogFilter(null,null,warehouse,null,true,0,100,"code");
            List<Map<String,Object>> units=new ArrayList<>();
            for(var unit:catalog.units(filter).getItems()) units.add(fields("id",unit.getDomain().getId(),"name",unit.getCode(),"capacityKg",decimal(unit.getDomain().getCapacityKg()),"occupiedKg",decimal(unit.getOccupiedKg()),"availableKg",decimal(unit.getDomain().getCapacityKg().subtract(unit.getOccupiedKg())),"storageType",unit.getDomain().getStorageType().name(),"minimumCelsius",decimal(unit.getDomain().getConditions().getMinimumCelsius()),"maximumCelsius",decimal(unit.getDomain().getConditions().getMaximumCelsius()),"hasAirflow",unit.getDomain().getConditions().hasAirflow()));
            result.put("units",units);
            return result;
        }
        );
    }
    public Map<String,Object> expense(String actor,String warehouse,Map<String,Object> input,String key) {
        var body=new OwnedInput(input,"category","amountBdt","spentOn","description");
        operations.execute(actor,"V3_WAREHOUSE_EXPENSE",key,()->inventory.requireWarehouse(actor,warehouse),()->{
            String category=body.text("category",30,true);
            if(!Set.of("ELECTRICITY","STAFF","MAINTENANCE","EQUIPMENT","RENT","CLEANING","TRANSPORT","OTHER").contains(category)) throw new IllegalArgumentException("Unknown expense category");
            var date=body.date("spentOn",true);
            if(date.isAfter(inventory.today())) throw new IllegalArgumentException("Paid expense cannot be future dated");
            String id=id();
            repository.append("warehouse-expenses",fields("id",id,"warehouse_id",warehouse,"actor_id",actor,"category",category,"amount_paisa",money(required(body.decimal("amountBdt"),"Amount")),"spent_on",date.toString(),"description",body.text("description",500,false),"created_at",clock.instant().toString()));
            return id;
        }
        ,warehouse,new TreeMap<>(input));
        return summary(actor,warehouse);
    }
}
