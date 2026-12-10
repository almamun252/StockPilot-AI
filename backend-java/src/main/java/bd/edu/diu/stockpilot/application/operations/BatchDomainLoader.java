package bd.edu.diu.stockpilot.application.operations;
import bd.edu.diu.stockpilot.application.account.UserFactory;
import bd.edu.diu.stockpilot.application.inventory.InventoryData;
import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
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
        public LoadedBatch(StorageBatch batch,Map<String,StorageCharge> charges) { this.batch=batch; this.charges=Map.copyOf(charges); }
        public StorageBatch getBatch() { return batch; }
        public StorageCharge charge(String persistedId) {
            StorageCharge charge=charges.get(persistedId);
            if (charge==null) { throw new IllegalStateException("Retained charge missing"); }
            return charge;
        }
    }
    public LoadedBatch batch(String id) {
        InventoryData.Batch stored=inventory.batch(id); InventoryData.Request r=inventory.request(stored.getRequestId());
        if (stored.getOriginalKg().compareTo(stored.getRemainingKg())!=0) { throw new IllegalStateException("Unsupported stock adjustment history"); }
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
        StorageRate pinned=null;
        for (StorageRate rate:catalog.rates(unit.getId())) { if (rate.getId().equals(stored.getRateId())) { pinned=rate; } }
        if (pinned==null) { throw new IllegalStateException("Retained rate missing"); }
        unit.registerRate(pinned);
        StockDeposit deposit=new StockDeposit(stored.getDepositId(),request,stored.getOriginalKg(),stored.getInitialCostBdt(),receiver,stored.getDepositedAt());
        StorageBatch batch=new InventoryService(new BillingService()).deposit(id,deposit,unit,stored.getExpiresOn());
        Map<String,StorageCharge> restored=new HashMap<>();
        for (Map<String,Object> row:operations.charges(id)) {
            if (!batch.getBilledUntil().equals(Instant.parse(row.get("starts_at").toString()))) { throw new IllegalStateException("Noncontiguous retained charges"); }
            StorageCharge charge=batch.closeCharge(Instant.parse(row.get("ends_at").toString()),new BillingService()).orElseThrow();
            if (charge.getAmount().compareTo(BigDecimal.valueOf(((Number)row.get("amount_paisa")).longValue(),2))!=0) { throw new IllegalStateException("Retained charge calculation mismatch"); }
            restored.put(row.get("id").toString(),charge);
        }
        if (!batch.getBilledUntil().equals(stored.getBilledUntil())) { throw new IllegalStateException("Billing cursor/history mismatch"); }
        return new LoadedBatch(batch,restored);
    }
}
