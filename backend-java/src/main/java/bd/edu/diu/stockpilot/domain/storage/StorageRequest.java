package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.product.Product;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.*;
import java.util.Objects;

public final class StorageRequest {
    private final String id;
    private final Customer owner;
    private final Product product;
    private final Warehouse warehouse;
    private final BigDecimal requestedKg;
    private final Instant submittedAt;
    private final LocalDate harvestOn;
    private final boolean ownProduce;
    private final String supplierLotReference;
    private RequestStatus status = RequestStatus.SUBMITTED;
    private IntakeInspection inspection;
    private Instant approvedAt;

    public StorageRequest(String id, Customer owner, Product product, Warehouse warehouse,
                          BigDecimal requestedKg, Instant submittedAt, LocalDate harvestOn,
                          boolean ownProduce, String supplierLotReference) {
        this.id = Checks.id(id);
        this.owner = Objects.requireNonNull(owner);
        this.product = Objects.requireNonNull(product);
        this.warehouse = Objects.requireNonNull(warehouse);
        this.requestedKg = Checks.quantity(requestedKg);
        this.submittedAt = Checks.instant(submittedAt);
        this.harvestOn = harvestOn;
        this.ownProduce = ownProduce;
        this.supplierLotReference = supplierLotReference;
        owner.validateStorageRequest(this);
    }

    public void inspect(User staff, ProductCondition condition, boolean accepted, Instant at, String notes) {
        warehouse.requireAssigned(staff, Operation.INSPECT);
        requireSubmitted();
        at = Checks.instant(at);
        if (at.isBefore(submittedAt) || (inspection != null && at.isBefore(inspection.getInspectedAt()))) {
            throw new InvalidTransactionException("Inspection must follow submission and earlier inspections");
        }
        inspection = new IntakeInspection(staff.getId(), condition, accepted, at, notes);
    }
    public void approve(WarehouseManager manager, Instant at) {
        warehouse.requireAssigned(manager, Operation.APPROVE);
        requireSubmitted();
        at = Checks.instant(at);
        if (inspection == null || !inspection.isAccepted() || inspection.getCondition() == ProductCondition.SPOILED
                || at.isBefore(inspection.getInspectedAt())) {
            throw new InvalidTransactionException("Approval requires an acceptable preceding intake inspection");
        }
        approvedAt = at;
        status = RequestStatus.APPROVED;
    }
    public void reject(WarehouseManager manager, String reason) {
        warehouse.requireAssigned(manager, Operation.APPROVE);
        requireSubmitted();
        Checks.text(reason, "Rejection reason");
        status = RequestStatus.REJECTED;
    }
    public void cancel(Customer actor) {
        if (!actor.getId().equals(owner.getId())
                || (status != RequestStatus.SUBMITTED && status != RequestStatus.APPROVED)) {
            throw new InvalidTransactionException("Request cannot be cancelled by this customer/in this state");
        }
        status = RequestStatus.CANCELLED;
    }
    private void requireSubmitted() {
        if (status != RequestStatus.SUBMITTED) { throw new InvalidTransactionException("Request is not submitted"); }
    }
    void markDeposited() {
        if (status != RequestStatus.APPROVED) { throw new InvalidTransactionException("Request already fulfilled or not approved"); }
        status = RequestStatus.DEPOSITED;
    }
    public String getId() { return id; }
    public Customer getOwner() { return owner; }
    public Product getProduct() { return product; }
    public Warehouse getWarehouse() { return warehouse; }
    public BigDecimal getRequestedKg() { return requestedKg; }
    public Instant getSubmittedAt() { return submittedAt; }
    public LocalDate getSubmittedDate() { return submittedAt.atZone(ZoneId.of("Asia/Dhaka")).toLocalDate(); }
    public LocalDate getHarvestOn() { return harvestOn; }
    public boolean isOwnProduce() { return ownProduce; }
    public String getSupplierLotReference() { return supplierLotReference; }
    public RequestStatus getStatus() { return status; }
    public Instant getApprovedAt() { return approvedAt; }
}

