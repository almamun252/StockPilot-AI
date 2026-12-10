package bd.edu.diu.stockpilot.application.operations;
import bd.edu.diu.stockpilot.application.account.UserFactory;
import bd.edu.diu.stockpilot.application.inventory.InventoryData;
import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Rebuilds committed domain evidence. These snapshots never authorize a current caller. */
public final class BatchDomainLoader {
    private final InventoryRepository inventory;
    private final CatalogRepository catalog;
    private final UserRepository users;
    private final UserFactory factory;
    private final StorageOperationsRepository operations;
    private ReleaseSalesRepository exits;
    public BatchDomainLoader(InventoryRepository inventory,CatalogRepository catalog,UserRepository users,UserFactory factory,StorageOperationsRepository operations,ReleaseSalesRepository exits) {
        this(inventory,catalog,users,factory,operations); this.exits=exits;
    }
    public BatchDomainLoader(InventoryRepository inventory,CatalogRepository catalog,UserRepository users,UserFactory factory,StorageOperationsRepository operations) {
        this.inventory=inventory; this.catalog=catalog; this.users=users; this.factory=factory; this.operations=operations;
    }
    public User historical(String id,Role role) {
        User user=users.findById(id).orElseThrow().getUser();
        return factory.create(id,user.getEmail(),user.getDisplayName(),role==null ? user.getRole() : role,AccountStatus.ACTIVE,
                user instanceof Customer c ? c.getPhone() : null,user instanceof Customer c ? c.getAddress() : null);
    }
    public static final class LoadedBatch {
        private final StorageBatch batch;
        private final Map<String,StorageCharge> charges;
        private final InventoryService engine;
        private final Map<String,StockRelease> releases;
        public LoadedBatch(StorageBatch batch,Map<String,StorageCharge> charges,InventoryService engine,Map<String,StockRelease> releases) {
            this.batch=batch; this.charges=Map.copyOf(charges); this.engine=engine; this.releases=Map.copyOf(releases);
        }
        public InventoryService engine() { return engine; }
        public StockRelease release(String id) { return Objects.requireNonNull(releases.get(id),"Retained release missing"); }
        public StorageBatch getBatch() { return batch; }
        public StorageCharge charge(String persistedId) {
            StorageCharge charge=charges.get(persistedId);
            if (charge==null) { throw new IllegalStateException("Retained charge missing"); }
            return charge;
        }
    }
    public LoadedBatch batch(String id) {
        InventoryData.Batch stored=inventory.batch(id); InventoryData.Request r=inventory.request(stored.getRequestId());
        Warehouse warehouse=catalog.warehouse(r.getWarehouseId()).getDomain();
        StorageRequest request=new StorageRequest(r.getId(),(Customer)historical(r.getOwnerId(),null),catalog.product(r.getProductId()).getDomain(),warehouse,
                r.getQuantityKg(),r.getSubmittedAt(),r.getHarvestOn(),r.isOwnProduce(),r.getSupplierLotReference());
        InventoryData.Inspection inspection=inventory.inspection(r.getApprovalInspectionId());
        User inspector=historical(inspection.getInspectorId(),inspection.getInspectorRole()); warehouse.assignStaff(inspector);
        request.inspect(inspector,inspection.getCondition(),inspection.isAccepted(),inspection.getInspectedAt(),inspection.getNotes());
        Map<String,Object> approval=inventory.events(r.getId()).stream().filter(e->"APPROVED".equals(e.get("toStatus"))).findFirst().orElseThrow();
        WarehouseManager approver=(WarehouseManager)historical((String)approval.get("actorId"),Role.WAREHOUSE_MANAGER);
        warehouse.assignStaff(approver); request.approve(approver,Instant.parse((String)approval.get("occurredAt")));
        User receiver=historical(stored.getReceivedBy(),null); warehouse.assignStaff(receiver);
        StorageUnit unit=null;
        for (StorageUnit candidate:warehouse.getUnits()) { if (candidate.getId().equals(stored.getUnitId())) { unit=candidate; } }
        if (unit==null) { throw new IllegalStateException("Retained unit association missing"); }
        if (unit.getCapacityKg().compareTo(stored.getOriginalKg())<0) {
            // Historical replay restores accepted capacity; current occupancy stays authoritative in SQL.
            warehouse.detachEmptyUnit(unit.getId());
            unit=new bd.edu.diu.stockpilot.application.catalog.StorageUnitFactory().create(unit.getId(),unit.getStorageType(),stored.getOriginalKg(),unit.getConditions());
            warehouse.attachUnit(unit);
        }
        StorageRate pinned=null;
        for (StorageRate rate:catalog.rates(unit.getId())) { if (rate.getId().equals(stored.getRateId())) { pinned=rate; } }
        if (pinned==null) { throw new IllegalStateException("Retained rate missing"); }
        unit.registerRate(pinned);
        StockDeposit deposit=new StockDeposit(stored.getDepositId(),request,stored.getOriginalKg(),stored.getInitialCostBdt(),receiver,stored.getDepositedAt());
        InventoryService engine=new InventoryService(new BillingService());
        StorageBatch batch=engine.deposit(id,deposit,unit,stored.getExpiresOn());
        Map<String,StorageCharge> restored=new HashMap<>();
        Map<String,StockRelease> releases=new HashMap<>();
        List<Map<String,Object>> chargeRows=operations.charges(id); int index=0;
        for (Map<String,Object> row:exits==null ? List.<Map<String,Object>>of() : exits.releases(id)) {
            Instant at=Instant.parse(row.get("released_at").toString());
            while (index<chargeRows.size() && !Instant.parse(chargeRows.get(index).get("ends_at").toString()).isAfter(at)) {
                restoreCharge(batch,chargeRows.get(index++),restored);
            }
            WithdrawalRequest withdrawal=withdrawal(row.get("withdrawal_id").toString(),batch,row);
            User operator=historical(row.get("released_by").toString(),null); warehouse.assignStaff(operator);
            List<Map<String,Object>> sales=exits.salesForRelease(row.get("id").toString()); StockRelease release;
            if (!sales.isEmpty() && "WAREHOUSE_DIRECT".equals(sales.get(0).get("origin"))) {
                Map<String,Object> sale=sales.get(0),terms=exits.intent(sale.get("sale_intent_id").toString());
                SaleIntent intent=intent(terms,withdrawal); engine.submitSaleIntent(intent);
                release=engine.executeDirectSale(row.get("id").toString(),intent,sale.get("id").toString(),operator,at);
            } else { release=engine.release(row.get("id").toString(),withdrawal,operator,at); }
            for (Map<String,Object> sale:sales) {
                SalesTransaction result;
                if ("WAREHOUSE_DIRECT".equals(sale.get("origin"))) { result=release.getSales().get(0); }
                else { result=engine.recordSale(sale.get("id").toString(),release,batch.getOwner(),decimal(sale,"quantity_grams",3),decimal(sale,"revenue_paisa",2),decimal(sale,"transport_paisa",2),decimal(sale,"other_cost_paisa",2),Instant.parse(sale.get("sold_at").toString())); }
                if (result.getInitialCost().compareTo(decimal(sale,"initial_cost_paisa",2))!=0 || result.getStorageCost().compareTo(decimal(sale,"storage_cost_paisa",2))!=0) { throw new IllegalStateException("Retained sale cost mismatch"); }
            }
            if (release.getInitialCost().compareTo(decimal(row,"initial_cost_paisa",2))!=0 || release.getStorageCost().compareTo(decimal(row,"storage_cost_paisa",2))!=0) { throw new IllegalStateException("Retained release cost mismatch"); }
            releases.put(release.getId(),release);
        }
        while (index<chargeRows.size()) { restoreCharge(batch,chargeRows.get(index++),restored); }
        if (!batch.getBilledUntil().equals(stored.getBilledUntil()) || batch.getRemainingKg().compareTo(stored.getRemainingKg())!=0) { throw new IllegalStateException("Batch/history mismatch"); }
        return new LoadedBatch(batch,restored,engine,releases);
    }
    public static BigDecimal decimal(Map<String,Object> row,String key,int scale) { return BigDecimal.valueOf(((Number)row.get(key)).longValue(),scale); }
    public WithdrawalRequest withdrawal(String id,StorageBatch batch,Map<String,Object> row) {
        WithdrawalRequest request=new WithdrawalRequest(id,batch,batch.getOwner(),decimal(row,"quantity_grams",3),Instant.parse(row.get("requested_at").toString()));
        if (row.get("approved_at")!=null) {
            WarehouseManager manager=(WarehouseManager)historical(row.get("approved_by").toString(),Role.WAREHOUSE_MANAGER);
            batch.getWarehouse().assignStaff(manager); request.approve(manager,Instant.parse(row.get("approved_at").toString()));
        }
        return request;
    }
    public SaleIntent intent(Map<String,Object> row,WithdrawalRequest withdrawal) {
        return new SaleIntent(row.get("id").toString(),withdrawal,withdrawal.getBatch().getOwner(),decimal(row,"revenue_paisa",2),decimal(row,"transport_paisa",2),decimal(row,"other_cost_paisa",2),Instant.parse(row.get("submitted_at").toString()));
    }
    private void restoreCharge(StorageBatch batch,Map<String,Object> row,Map<String,StorageCharge> restored) {
            if (!batch.getBilledUntil().equals(Instant.parse(row.get("starts_at").toString()))) { throw new IllegalStateException("Noncontiguous retained charges"); }
            StorageCharge charge=batch.closeCharge(Instant.parse(row.get("ends_at").toString()),new BillingService()).orElseThrow();
            if (charge.getQuantityKg().compareTo(decimal(row,"quantity_grams",3))!=0 || charge.getAmount().compareTo(decimal(row,"amount_paisa",2))!=0) { throw new IllegalStateException("Retained charge calculation mismatch"); }
            restored.put(row.get("id").toString(),charge);
    }
}
