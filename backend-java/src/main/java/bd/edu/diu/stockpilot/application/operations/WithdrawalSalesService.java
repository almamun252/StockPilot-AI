package bd.edu.diu.stockpilot.application.operations;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.*;
import java.time.*;
import java.util.*;

/** Coordinates durable transactions; the existing domain owns release and sale calculations. */
public final class WithdrawalSalesService {
    private final ReleaseSalesRepository repository;
    private final StorageOperationsRepository storage;
    private final CatalogRepository catalog;
    private final AccountService accounts;
    private final IntakeService intake;
    private final BatchDomainLoader loader;
    private final RecordedOperations operations;
    private final TransactionTemplate transactions;
    private final Clock clock;
    public WithdrawalSalesService(ReleaseSalesRepository repository,StorageOperationsRepository storage,CatalogRepository catalog,
            AccountService accounts,IntakeService intake,BatchDomainLoader loader,RecordedOperations operations,TransactionTemplate transactions,Clock clock) {
        this.repository=repository; this.storage=storage; this.catalog=catalog; this.accounts=accounts; this.intake=intake;
        this.loader=loader; this.operations=operations; this.transactions=transactions; this.clock=clock;
    }
    private User actor(String id) { return accounts.requireActive(id).getUser(); }
    private void conflict(String message) { throw new AccountException(AccountException.Kind.CONFLICT,message); }
    private void missing() { throw new AccountException(AccountException.Kind.NOT_FOUND,"Withdrawal or sales resource not found"); }
    private void scope(String actor,Map<String,Object> row,boolean financial) {
        User user=actor(actor);
        boolean allowed=user instanceof Customer ? actor.equals(row.get("owner_id")) :
                (user instanceof WarehouseManager || !financial && user.getRole()==Role.WAREHOUSE_STAFF) && catalog.assigned(row.get("warehouse_id").toString(),actor);
        if (!allowed) { missing(); }
    }
    private Customer owner(String actor,String batch) {
        var b=intake.batch(actor,Checks.id(batch)); var r=intake.request(actor,b.getRequestId()); User user=actor(actor);
        if (!(user instanceof Customer) || !actor.equals(r.getOwnerId())) { missing(); }
        return (Customer)user;
    }
    private User operator(String actor,Map<String,Object> row,boolean managerOnly) {
        scope(actor,row,false); User user=actor(actor); String warehouse=row.get("warehouse_id").toString();
        if (!(user instanceof WarehouseManager) && (managerOnly || user.getRole()!=Role.WAREHOUSE_STAFF)) { missing(); }
        if (!catalog.warehouse(warehouse).isActive()) { conflict("Warehouse is inactive"); }
        return user;
    }
    private void state(Map<String,Object> row,String expected) { if (!expected.equals(row.get("status"))) { conflict("Withdrawal has an incompatible status"); } }
    private String id() { return UUID.randomUUID().toString(); }
    private String buyer(String text) { text=Checks.text(text,"Buyer reference"); if (text.length()>254) { throw new IllegalArgumentException("Buyer reference too long"); } return text; }
    private BigDecimal decimal(Map<String,Object> row,String field,int scale) { return BatchDomainLoader.decimal(row,field,scale); }
    public Map<String,Object> request(String actor,String batch,BigDecimal quantity,String key) {
        String result=operations.execute(actor,"P08_REQUEST",key,()->owner(actor,batch),()->{
            Customer customer=owner(actor,batch); StorageBatch domain=loader.batch(batch).getBatch();
            if (Checks.quantity(quantity).compareTo(domain.getRemainingKg())>0) { conflict("Withdrawal exceeds remaining stock"); }
            WithdrawalRequest request=new WithdrawalRequest(id(),domain,customer,quantity,clock.instant());
            repository.saveWithdrawal(request,actor,clock.instant()); return request.getId();
        },batch,quantity);
        return withdrawal(actor,result);
    }
    public Map<String,Object> decide(String actor,String id,String action,String reason,String key) {
        String result=operations.execute(actor,"P08_"+action,key,()->{
            var row=repository.withdrawal(Checks.id(id));
            if (action.equals("CANCEL")) { owner(actor,row.get("batch_id").toString()); } else { operator(actor,row,true); }
        },()->{
            var row=repository.withdrawal(id); String old=row.get("status").toString();
            var batch=loader.batch(row.get("batch_id").toString()).getBatch(); var request=loader.withdrawal(id,batch,row);
            User user=actor(actor); if (!action.equals("CANCEL")) { batch.getWarehouse().assignStaff(user); }
            switch(action) {
                case "APPROVE" -> { state(row,"SUBMITTED"); accounts.requireActive(row.get("owner_id").toString()); request.approve((WarehouseManager)user,clock.instant()); }
                case "REJECT" -> { state(row,"SUBMITTED"); request.reject((WarehouseManager)user,Checks.text(reason,"Rejection reason")); }
                case "CANCEL" -> {
                    if (!old.equals("SUBMITTED") && !old.equals("APPROVED")) { conflict("Withdrawal cannot be cancelled"); }
                    if (repository.pendingIntent(id).isPresent()) { conflict("Cancel the pending sale intent first"); }
                    request.cancel((Customer)user);
                }
                default -> throw new IllegalArgumentException("Unknown decision");
            }
            repository.transition(id,old,request.getStatus(),actor,action.equals("REJECT") ? reason : action,clock.instant()); return id;
        },id,action,reason);
        return withdrawal(actor,result);
    }
    public Map<String,Object> withdrawal(String actor,String id) {
        return transactions.execute(s->{
            var row=repository.withdrawal(Checks.id(id)); scope(actor,row,false); Map<String,Object> out=new LinkedHashMap<>();
            for (String field:List.of("id","batch_id","owner_id","warehouse_id","product_id","status","requested_at","approved_at","approved_by","decision_reason")) { out.put(field,row.get(field)); }
            out.put("quantityKg",decimal(row,"quantity_grams",3).toPlainString()); out.put("history",repository.history(id)); return out;
        });
    }
    private void version(long actual,String match) {
        if (match==null) { throw new AccountException(AccountException.Kind.PRECONDITION,"If-Match batch version is required"); }
        if (!match.equals("\""+actual+"\"")) { throw new StaleBatchException(); }
    }
    public Map<String,Object> release(String actor,String withdrawal,BigDecimal quantity,String match,String key,boolean direct) {
        String result=operations.execute(actor,direct ? "P08_DIRECT_RELEASE" : "P08_RELEASE",key,()->operator(actor,repository.withdrawal(Checks.id(withdrawal)),false),()->{
            var row=repository.withdrawal(withdrawal); state(row,"APPROVED");
            accounts.requireActive(row.get("owner_id").toString());
            var stored=intake.batch(actor,row.get("batch_id").toString()); version(stored.getVersion(),match);
            if (Checks.quantity(quantity).compareTo(decimal(row,"quantity_grams",3))!=0) { conflict("Actual quantity must equal approved withdrawal quantity"); }
            var loaded=loader.batch(stored.getId()); StorageBatch batch=loaded.getBatch(); var request=loader.withdrawal(withdrawal,batch,row);
            User operator=operator(actor,row,false); batch.getWarehouse().assignStaff(operator);
            var pending=repository.pendingIntent(withdrawal); StockRelease release; int before=batch.getCharges().size();
            if (direct) {
                if (pending.isEmpty()) { conflict("Owner-confirmed pending sale intent required"); }
                SaleIntent intent=loader.intent(pending.orElseThrow(),request); loaded.engine().submitSaleIntent(intent);
                release=loaded.engine().executeDirectSale(id(),intent,id(),operator,clock.instant());
            } else {
                if (pending.isPresent()) { conflict("Execute or cancel owner-confirmed sale intent first"); }
                release=loaded.engine().release(id(),request,operator,clock.instant());
            }
            // Persist the old-quantity billing segment before the guarded batch update.
            for (int i=before;i<batch.getCharges().size();i++) { storage.saveCharge(batch.getCharges().get(i)); }
            repository.saveRelease(release,stored.getVersion());
            repository.transition(withdrawal,"APPROVED",WithdrawalStatus.EXECUTED,actor,"Physical release completed",clock.instant());
            if (direct) { new ProfitAnalysisService(new BillingService()).analyze(release.getSales().get(0)); repository.saveSale(release.getSales().get(0),actor,pending.orElseThrow().get("buyer_reference").toString()); }
            return release.getId();
        },withdrawal,quantity,match,direct);
        return release(actor,result);
    }
    public Map<String,Object> intent(String actor,String withdrawal,BigDecimal revenue,BigDecimal transport,BigDecimal other,String buyer,String key) {
        String result=operations.execute(actor,"P08_INTENT",key,()->owner(actor,repository.withdrawal(Checks.id(withdrawal)).get("batch_id").toString()),()->{
            var row=repository.withdrawal(withdrawal); state(row,"APPROVED"); var batch=loader.batch(row.get("batch_id").toString()).getBatch();
            SaleIntent intent=new SaleIntent(id(),loader.withdrawal(withdrawal,batch,row),owner(actor,batch.getId()),revenue,transport,other,clock.instant());
            repository.saveIntent(intent,actor,buyer(buyer)); return intent.getId();
        },withdrawal,revenue,transport,other,buyer);
        return intentView(actor,result);
    }
    public Map<String,Object> intentView(String actor,String id) {
        return transactions.execute(s->{
            var row=repository.intent(Checks.id(id)); var withdrawal=repository.withdrawal(row.get("withdrawal_id").toString()); scope(actor,withdrawal,true);
            Map<String,Object> out=new LinkedHashMap<>();
            for (String field:List.of("id","withdrawal_id","status","buyer_reference","submitted_at")) { out.put(field,row.get(field)); }
            out.put("currency","BDT"); out.put("revenueBdt",decimal(row,"revenue_paisa",2).toPlainString());
            out.put("transportBdt",decimal(row,"transport_paisa",2).toPlainString()); out.put("otherCostBdt",decimal(row,"other_cost_paisa",2).toPlainString()); return out;
        });
    }
    public Map<String,Object> cancelIntent(String actor,String id,String key) {
        operations.execute(actor,"P08_CANCEL_INTENT",key,()->owner(actor,repository.withdrawal(repository.intent(Checks.id(id)).get("withdrawal_id").toString()).get("batch_id").toString()),()->{
            var row=repository.intent(id); if (!"PENDING".equals(row.get("status"))) { conflict("Intent is not pending"); }
            var w=repository.withdrawal(row.get("withdrawal_id").toString()); var batch=loader.batch(w.get("batch_id").toString()).getBatch();
            loader.intent(row,loader.withdrawal(w.get("id").toString(),batch,w)).cancel(owner(actor,batch.getId())); repository.cancelIntent(id); return id;
        },id); return intentView(actor,id);
    }
    public Map<String,Object> sell(String actor,String release,BigDecimal quantity,BigDecimal revenue,BigDecimal transport,BigDecimal other,Instant soldAt,String buyer,String key) {
        String result=operations.execute(actor,"P08_SALE",key,()->owner(actor,repository.release(Checks.id(release)).get("batch_id").toString()),()->{
            if (Checks.instant(soldAt).isAfter(clock.instant())) { throw new IllegalArgumentException("Sale date cannot be in the future"); }
            var row=repository.release(release); var loaded=loader.batch(row.get("batch_id").toString());
            SalesTransaction sale=loaded.engine().recordSale(id(),loaded.release(release),owner(actor,loaded.getBatch().getId()),quantity,revenue,transport,other,soldAt);
            new ProfitAnalysisService(new BillingService()).analyze(sale);
            repository.saveSale(sale,actor,buyer(buyer)); return sale.getId();
        },release,quantity,revenue,transport,other,soldAt,buyer);
        return sale(actor,result);
    }
    public Map<String,Object> release(String actor,String id) {
        return transactions.execute(s->{
            var row=repository.release(Checks.id(id)); scope(actor,row,false); var loaded=loader.batch(row.get("batch_id").toString()); StockRelease release=loaded.release(id);
            Map<String,Object> out=new LinkedHashMap<>();
            for (String field:List.of("id","withdrawal_id","batch_id","owner_id","warehouse_id","product_id","released_by","released_at")) { out.put(field,row.get(field)); }
            out.put("quantityKg",release.getQuantityKg().toPlainString()); out.put("eligibleUnsoldKg",release.getUnsoldKg().toPlainString());
            if (actor(actor) instanceof Customer || actor(actor) instanceof WarehouseManager) {
                out.put("initialCostBdt",release.getInitialCost().toPlainString()); out.put("storageCostBdt",release.getStorageCost().toPlainString());
                List<Map<String,Object>> sales=new ArrayList<>(); for (var sale:repository.salesForRelease(id)) { sales.add(sale(actor,sale.get("id").toString())); } out.put("sales",sales);
            }
            return out;
        });
    }
    private void profit(Map<String,Object> out,BigDecimal amount,BigDecimal fees) {
        out.put("currency","BDT"); out.put("profitBeforeUnallocatedHandlingBdt",amount.toPlainString());
        out.put("unallocatedOwnerHandlingBdt",fees.toPlainString()); out.put("realizedProfitBdt",fees.signum()==0 ? amount.toPlainString() : null);
        out.put("costCompleteness",fees.signum()==0 ? "COMPLETE_RECORDED_COSTS" : "HANDLING_ALLOCATION_PENDING");
        out.put("unrealizedProfitBdt",null);
    }
    public Map<String,Object> sale(String actor,String id) {
        return transactions.execute(s->{
            var row=repository.sale(Checks.id(id)); scope(actor,row,true); var loaded=loader.batch(row.get("batch_id").toString());
            SalesTransaction sale=loaded.release(row.get("release_id").toString()).getSales().stream().filter(x->x.getId().equals(id)).findFirst().orElseThrow();
            Map<String,Object> out=new LinkedHashMap<>(); for (String field:List.of("id","release_id","sale_intent_id","batch_id","owner_id","warehouse_id","product_id","origin","sold_at","buyer_reference")) { out.put(field,row.get(field)); }
            out.put("quantityKg",sale.getQuantityKg().toPlainString()); out.put("revenueBdt",sale.getRevenue().toPlainString());
            out.put("averageSellingPriceBdtPerKg",sale.getRevenue().divide(sale.getQuantityKg(),6,RoundingMode.HALF_UP).toPlainString());
            out.put("initialCostBdt",sale.getInitialCost().toPlainString()); out.put("storageCostBdt",sale.getStorageCost().toPlainString());
            out.put("transportCostBdt",sale.getTransportCost().toPlainString()); out.put("otherCostBdt",sale.getOtherCost().toPlainString());
            profit(out,new ProfitAnalysisService(new BillingService()).analyze(sale).getNetProfit(),repository.unallocatedFees(row.get("owner_id").toString(),row.get("warehouse_id").toString())); return out;
        });
    }
    public List<Map<String,Object>> list(String actor,String kind,String warehouse,String batch,String status,int page,int size) {
        BillingApplicationService.page(page,size); if (warehouse!=null) { Checks.id(warehouse); } if (batch!=null) { Checks.id(batch); }
        return transactions.execute(s->{
            User user=actor(actor); boolean customer=user instanceof Customer;
            boolean operationalHistory=kind.equals("withdrawals") || kind.equals("releases");
            if (!customer && !(user instanceof WarehouseManager) && !(operationalHistory && user.getRole()==Role.WAREHOUSE_STAFF)) { missing(); }
            List<Map<String,Object>> result=new ArrayList<>();
            for (var row:repository.list(kind,actor,customer,warehouse,batch,status,page,size)) {
                String id=row.get("id").toString(); result.add(switch(kind) { case "withdrawals" -> withdrawal(actor,id); case "releases" -> release(actor,id); case "sales" -> sale(actor,id); default -> throw new IllegalArgumentException("Unknown history"); });
            }
            return result;
        });
    }
    public Map<String,Object> summary(String actor,String warehouse) {
        if (warehouse!=null) { Checks.id(warehouse); }
        return transactions.execute(s->{
            User user=actor(actor); if (!(user instanceof Customer) && !(user instanceof WarehouseManager)) { missing(); }
            var totals=repository.totals(actor,user instanceof Customer,warehouse); Map<String,Object> out=new LinkedHashMap<>();
            for (String field:List.of("revenue","initial","storage","transport","other")) { out.put(field+"Bdt",decimal(totals,field,2).toPlainString()); }
            // The same immutable profit value object calculates aggregated recorded financial facts.
            var analysis=new bd.edu.diu.stockpilot.domain.market.ProfitAnalysis(decimal(totals,"revenue",2),decimal(totals,"initial",2),decimal(totals,"storage",2),decimal(totals,"transport",2),decimal(totals,"other",2),"Realized sales only; excludes warehouse receipts");
            profit(out,analysis.getNetProfit(),repository.scopedFees(actor,user instanceof Customer,warehouse)); out.put("soldKg",decimal(totals,"grams",3).toPlainString()); return out;
        });
    }
    public Map<String,Object> preview(String actor,String withdrawal) {
        return transactions.execute(s->{
            var row=repository.withdrawal(Checks.id(withdrawal)); scope(actor,row,true); var loaded=loader.batch(row.get("batch_id").toString());
            BigDecimal accrued=new BillingService().estimate(loaded.getBatch(),clock.instant());
            for (String charge:storage.uninvoicedChargeIds(loaded.getBatch().getId())) { accrued=accrued.add(loaded.charge(charge).getAmount()); }
            BigDecimal outstanding=new BigDecimal("0.00"); List<Map<String,Object>> invoices=new ArrayList<>();
            for (var invoice:repository.customerInvoices(row.get("owner_id").toString(),row.get("warehouse_id").toString())) {
                BigDecimal total=decimal(invoice,"total_paisa",2),paid=decimal(invoice,"paid_paisa",2); outstanding=outstanding.add(total.subtract(paid));
                invoices.add(Map.of("id",invoice.get("id"),"totalBdt",total.toPlainString(),"paidBdt",paid.toPlainString(),"outstandingBdt",total.subtract(paid).toPlainString()));
            }
            return Map.of("withdrawalId",withdrawal,"batchVersion",intake.batch(actor,loaded.getBatch().getId()).getVersion(),"currency","BDT","accruedUnbilledStorageBdt",accrued.toPlainString(),"ownerWarehouseOutstandingBdt",outstanding.toPlainString(),"issuedInvoices",invoices,"releaseRequiresPayment",false,"isEstimate",true);
        });
    }
}
