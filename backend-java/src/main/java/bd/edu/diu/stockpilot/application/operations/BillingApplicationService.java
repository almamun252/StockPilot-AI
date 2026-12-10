package bd.edu.diu.stockpilot.application.operations;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.BillingService;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class BillingApplicationService {
    private final StorageOperationsRepository repository;
    private final CatalogRepository catalog;
    private final AccountService accounts;
    private final IntakeService intake;
    private final BatchDomainLoader loader;
    private final RecordedOperations operations;
    private final TransactionTemplate transactions;
    private final Clock clock;
    public BillingApplicationService(StorageOperationsRepository repository,CatalogRepository catalog,AccountService accounts,IntakeService intake,
            BatchDomainLoader loader,RecordedOperations operations,TransactionTemplate transactions,Clock clock) {
        this.repository=repository; this.catalog=catalog; this.accounts=accounts; this.intake=intake; this.loader=loader;
        this.operations=operations; this.transactions=transactions; this.clock=clock;
    }
    private void forbidden() { throw new AccountException(AccountException.Kind.FORBIDDEN,"Assigned warehouse manager required"); }
    private void conflict(String message) { throw new AccountException(AccountException.Kind.CONFLICT,message); }
    private User actor(String id) { return accounts.requireActive(id).getUser(); }
    private WarehouseManager manager(String id,String warehouse) {
        User user=actor(id);
        if (!(user instanceof WarehouseManager) || !catalog.assigned(warehouse,id)) { forbidden(); }
        if (!catalog.warehouse(warehouse).isActive()) { conflict("Warehouse is inactive"); }
        return (WarehouseManager)user;
    }
    private void financialScope(String id,String owner,String warehouse) {
        User user=actor(id);
        boolean permitted=user instanceof Customer ? id.equals(owner) : user instanceof WarehouseManager && catalog.assigned(warehouse,id);
        if (!permitted) { throw new AccountException(AccountException.Kind.NOT_FOUND,"Financial resource not found"); }
    }
    private Map<String,Object> visible(String actor,String id) {
        Map<String,Object> row=repository.invoice(Checks.id(id));
        financialScope(actor,row.get("owner_id").toString(),row.get("warehouse_id").toString()); return row;
    }
    private Instant cutoff(Instant at) {
        Checks.instant(at);
        if (at.isAfter(clock.instant())) { throw new IllegalArgumentException("Billing cutoff cannot be in the future"); }
        return at;
    }
    private BigDecimal money(Object paisa) { return BigDecimal.valueOf(((Number)paisa).longValue(),2); }
    private Invoice reconstruct(Map<String,Object> row) {
        String id=row.get("id").toString();
        Invoice invoice=new Invoice(id,(Customer)loader.historical(row.get("owner_id").toString(),null),catalog.warehouse(row.get("warehouse_id").toString()).getDomain());
        Map<String,BatchDomainLoader.LoadedBatch> batches=new HashMap<>();
        for (Map<String,Object> item:repository.items(id)) {
            if ("STORAGE".equals(item.get("kind"))) {
                String batch=item.get("batch_id").toString();
                if (!batches.containsKey(batch)) { batches.put(batch,loader.batch(batch)); }
                invoice.addStorageCharge(batches.get(batch).charge(item.get("charge_id").toString()));
            } else { invoice.addHandlingCharge(item.get("description").toString(),money(item.get("amount_paisa"))); }
        }
        if ("ISSUED".equals(row.get("status"))) {
            WarehouseManager issuer=(WarehouseManager)loader.historical(row.get("issued_by").toString(),Role.WAREHOUSE_MANAGER);
            invoice.getWarehouse().assignStaff(issuer); invoice.issue(issuer,Instant.parse(row.get("issued_at").toString()));
            for (Map<String,Object> p:repository.payments(id)) {
                WarehouseManager receiver=(WarehouseManager)loader.historical(p.get("received_by").toString(),Role.WAREHOUSE_MANAGER);
                invoice.getWarehouse().assignStaff(receiver);
                invoice.recordPayment(p.get("id").toString(),money(p.get("amount_paisa")),p.get("receipt_reference").toString(),receiver,Instant.parse(p.get("paid_at").toString()));
            }
        } else if (!"DRAFT".equals(row.get("status"))) { conflict("Unsupported historical invoice status"); }
        return invoice;
    }
    private Map<String,Object> view(String actor,String id) {
        Map<String,Object> row=visible(actor,id); Invoice invoice=reconstruct(row); Map<String,Object> out=new LinkedHashMap<>();
        out.put("id",id); out.put("ownerId",invoice.getOwner().getId()); out.put("warehouseId",invoice.getWarehouse().getId()); out.put("status",invoice.getStatus());
        out.put("paymentState",invoice.getStatus()==InvoiceStatus.DRAFT ? "NOT_ISSUED" : invoice.getPaymentState());
        out.put("currency","BDT"); out.put("createdAt",row.get("created_at")); out.put("issuedAt",row.get("issued_at"));
        out.put("totalBdt",invoice.total().toPlainString()); out.put("paidBdt",invoice.paid().toPlainString()); out.put("outstandingBdt",invoice.outstanding().toPlainString());
        List<Map<String,Object>> items=new ArrayList<>();
        for (Map<String,Object> item:repository.items(id)) {
            Map<String,Object> entry=new LinkedHashMap<>(); entry.put("id",item.get("id")); entry.put("description",item.get("description")); entry.put("kind",item.get("kind"));
            entry.put("batchId",item.get("batch_id")); entry.put("chargeId",item.get("charge_id")); entry.put("amountBdt",money(item.get("amount_paisa")).toPlainString()); items.add(entry);
        }
        out.put("items",items);
        List<Map<String,Object>> payments=new ArrayList<>();
        for (Map<String,Object> payment:repository.payments(id)) {
            payments.add(Map.of("id",payment.get("id"),"amountBdt",money(payment.get("amount_paisa")).toPlainString(),
                    "receiptReference",payment.get("receipt_reference"),"receivedBy",payment.get("received_by"),"paidAt",payment.get("paid_at")));
        }
        out.put("payments",payments); return out;
    }
    public Map<String,Object> invoice(String actor,String id) { return transactions.execute(s->view(actor,id)); }
    public List<Map<String,Object>> invoices(String actor,String warehouse,int page,int size) {
        page(page,size); if (warehouse!=null) { Checks.id(warehouse); }
        return transactions.execute(s->{
            User user=actor(actor);
            if (!(user instanceof Customer) && !(user instanceof WarehouseManager)) { forbidden(); }
            List<Map<String,Object>> result=new ArrayList<>();
            for (Map<String,Object> row:repository.invoices(actor,user instanceof Customer,warehouse,page,size)) { result.add(view(actor,row.get("id").toString())); }
            return result;
        });
    }
    public static void page(int page,int size) { if (page<0 || page>1000000 || size<1 || size>100) { throw new IllegalArgumentException("Invalid page/size"); } }
    public Map<String,Object> estimate(String actor,String batchId,Instant asOf) {
        return transactions.execute(s->{
            var row=intake.batch(actor,batchId); var request=intake.request(actor,row.getRequestId());
            financialScope(actor,request.getOwnerId(),request.getWarehouseId()); cutoff(asOf);
            StorageBatch batch=loader.batch(batchId).getBatch();
            BigDecimal unbilled=new BillingService().estimate(batch,asOf); BigDecimal closed=new BigDecimal("0.00");
            for (Map<String,Object> c:repository.charges(batchId)) { closed=closed.add(money(c.get("amount_paisa"))); }
            return Map.of("batchId",batchId,"currency","BDT","asOf",asOf,"rateSnapshotId",row.getRateId(),
                    "billedUntil",batch.getBilledUntil(),"accruedUnbilledBdt",unbilled.add(closedUnclaimed(batchId)).toPlainString(),"closedStorageChargesBdt",closed.toPlainString(),
                    "estimatedTotalStorageBdt",Checks.money(closed.add(unbilled)).toPlainString(),"isEstimate",true);
        });
    }
    public List<Map<String,Object>> preview(String actor,String warehouse,Instant at) {
        return transactions.execute(s->{
            manager(actor,Checks.id(warehouse)); cutoff(at); List<Map<String,Object>> result=new ArrayList<>();
            for (String batch:repository.batchIds(actor,false,warehouse)) {
                if (!intake.batch(actor,batch).getDepositedAt().isAfter(at)) { result.add(estimate(actor,batch,at)); }
            }
            return result;
        });
    }
    private void issuedNotifications(Invoice invoice,Instant at) {
        String id=invoice.getId(),owner=invoice.getOwner().getId();
        repository.notifyOnce(owner,null,"BILLING","INVOICE_ISSUED",id,"issued:"+id,"A storage invoice has been issued",at);
        if (invoice.outstanding().signum()>0) { repository.notifyOnce(owner,null,"BILLING","OUTSTANDING",id,"outstanding:"+id,"A storage invoice has an outstanding balance",at); }
    }
    public List<Map<String,Object>> generate(String actor,String warehouse,Instant end,String key) {
        String run=operations.execute(actor,"P07_BILLING_RUN",key,()->manager(actor,Checks.id(warehouse)),()->{
            cutoff(end); String id=UUID.randomUUID().toString(); repository.createRun(id,warehouse,end,actor,clock.instant());
            Map<String,Invoice> invoices=new LinkedHashMap<>();
            WarehouseManager manager=manager(actor,warehouse);
            List<String> batchIds=repository.batchIds(actor,false,warehouse);
            for (String batchId:batchIds) {
                var loaded=loader.batch(batchId); StorageBatch batch=loaded.getBatch();
                if (batch.getDeposit().getDepositedAt().isAfter(end)) { continue; }
                Instant start=batch.getBilledUntil();
                if (end.isBefore(start)) { conflict("Cutoff predates an already billed cursor"); }
                List<StorageCharge> pending=new ArrayList<>();
                for (String chargeId:repository.uninvoicedChargeIds(batchId)) { pending.add(loaded.charge(chargeId)); }
                Optional<StorageCharge> charge=batch.closeCharge(end,new BillingService());
                if (charge.isPresent()) { repository.saveCharge(charge.get()); repository.advanceCursor(batchId,start,end); pending.add(charge.get()); }
                if (pending.isEmpty()) { continue; }
                String owner=batch.getOwner().getId(); Invoice invoice=invoices.get(owner);
                if (invoice==null) { invoice=new Invoice(UUID.randomUUID().toString(),batch.getOwner(),batch.getWarehouse()); invoices.put(owner,invoice); }
                for (StorageCharge segment:pending) { invoice.addStorageCharge(segment); }
            }
            for (Invoice invoice:invoices.values()) {
                invoice.getWarehouse().assignStaff(manager); invoice.issue(manager,clock.instant());
                repository.saveInvoice(invoice,id,actor,clock.instant()); issuedNotifications(invoice,clock.instant());
            }
            return id;
        },warehouse,end);
        return transactions.execute(s->{ List<Map<String,Object>> result=new ArrayList<>(); for (String id:repository.runInvoices(run)) { result.add(view(actor,id)); } return result; });
    }
    public Map<String,Object> draft(String actor,String owner,String warehouse,String key) {
        String id=operations.execute(actor,"P07_DRAFT",key,()->manager(actor,Checks.id(warehouse)),()->{
            User customer=accounts.requireActive(Checks.id(owner)).getUser();
            if (!(customer instanceof Customer)) { throw new IllegalArgumentException("Customer account required"); }
            Invoice invoice=new Invoice(UUID.randomUUID().toString(),(Customer)customer,catalog.warehouse(warehouse).getDomain());
            repository.saveInvoice(invoice,null,actor,clock.instant()); return invoice.getId();
        },owner,warehouse);
        return invoice(actor,id);
    }
    public Map<String,Object> addHandling(String actor,String id,String description,BigDecimal amount,String key) {
        operations.execute(actor,"P07_HANDLING",key,()->{ var row=repository.invoice(Checks.id(id)); manager(actor,row.get("warehouse_id").toString()); },()->{
            Invoice invoice=reconstruct(repository.invoice(id)); InvoiceItem item=invoice.addHandlingCharge(description,amount); repository.saveItem(item); return id;
        },id,description,amount);
        return invoice(actor,id);
    }
    public Map<String,Object> issue(String actor,String id,String key) {
        operations.execute(actor,"P07_ISSUE",key,()->{ var row=repository.invoice(Checks.id(id)); manager(actor,row.get("warehouse_id").toString()); },()->{
            Invoice invoice=reconstruct(repository.invoice(id)); WarehouseManager manager=manager(actor,invoice.getWarehouse().getId());
            invoice.getWarehouse().assignStaff(manager); invoice.issue(manager,clock.instant()); repository.issue(id,actor,clock.instant());
            issuedNotifications(invoice,clock.instant()); return id;
        },id);
        return invoice(actor,id);
    }
    public Map<String,Object> pay(String actor,String id,BigDecimal amount,String reference,String key) {
        operations.execute(actor,"P07_PAYMENT",key,()->{ var row=repository.invoice(Checks.id(id)); manager(actor,row.get("warehouse_id").toString()); },()->{
            Invoice invoice=reconstruct(repository.invoice(id)); WarehouseManager manager=manager(actor,invoice.getWarehouse().getId());
            invoice.getWarehouse().assignStaff(manager); invoice.recordPayment(UUID.randomUUID().toString(),amount,reference,manager,clock.instant());
            InvoicePayment payment=invoice.getPayments().get(invoice.getPayments().size()-1);
            repository.savePayment(id,payment,actor);
            if (invoice.outstanding().signum()==0) { repository.resolveOutstanding(id,clock.instant()); }
            return id;
        },id,amount,reference);
        return invoice(actor,id);
    }
    private BigDecimal closedUnclaimed(String batch) {
        BigDecimal total=new BigDecimal("0.00"); Set<String> ids=new HashSet<>(repository.uninvoicedChargeIds(batch));
        for (Map<String,Object> c:repository.charges(batch)) { if (ids.contains(c.get("id").toString())) { total=total.add(money(c.get("amount_paisa"))); } }
        return total;
    }
    public Map<String,Object> summary(String actor,String warehouse) {
        return transactions.execute(s->{
            User user=actor(actor);
            if (!(user instanceof Customer) && !(user instanceof WarehouseManager) && user.getRole()!=Role.SYSTEM_ADMIN) { forbidden(); }
            if (warehouse!=null) { Checks.id(warehouse); }
            String scope=user instanceof Customer ? "CUSTOMER" : user instanceof WarehouseManager ? "MANAGER" : "ADMIN";
            Map<String,Object> sums=repository.financialTotals(actor,scope,warehouse); Map<String,Object> out=new LinkedHashMap<>();
            out.put("currency","BDT");
            for (String field:List.of("issued","collected","storage","handling")) { out.put(field+"Bdt",money(sums.get(field)).toPlainString()); }
            out.put("outstandingBdt",money(sums.get("issued")).subtract(money(sums.get("collected"))).toPlainString());
            if (user.getRole()!=Role.SYSTEM_ADMIN) {
                BigDecimal accrued=new BigDecimal("0.00");
                for (String batch:repository.batchIds(actor,user instanceof Customer,warehouse)) {
                    accrued=Checks.money(accrued.add(new BillingService().estimate(loader.batch(batch).getBatch(),clock.instant()).add(closedUnclaimed(batch))));
                }
                out.put("accruedUnbilledBdt",accrued.toPlainString());
            }
            out.put("excludesProductValueAndSales",true); return out;
        });
    }
}
