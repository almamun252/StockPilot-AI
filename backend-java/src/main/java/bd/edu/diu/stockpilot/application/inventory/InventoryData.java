package bd.edu.diu.stockpilot.application.inventory;
import bd.edu.diu.stockpilot.domain.enums.*;
import java.math.BigDecimal;
import java.time.*;
/** Typed persistence facts; current authorization and domain operations are explicit in IntakeService. */
public final class InventoryData {
    private InventoryData() { }
    public static final class Request {
        private final String id;
        private final String ownerId;
        private final String productId;
        private final String warehouseId;
        private final BigDecimal quantityKg;
        private final Instant submittedAt;
        private final LocalDate harvestOn;
        private final boolean ownProduce;
        private final String supplierLotReference;
        private final RequestStatus status;
        private final String decidedBy;
        private final Instant decidedAt;
        private final String approvalInspectionId;
        private final String reason;
        private final StorageType preferredStorageType;
        private final BigDecimal estimatedInitialCostBdt;
        private final Integer intendedStorageDays;
        private final String notes;
        public Request(String id, String ownerId, String productId, String warehouseId, BigDecimal quantityKg, Instant submittedAt, LocalDate harvestOn, boolean ownProduce, String supplierLotReference, RequestStatus status, String decidedBy, Instant decidedAt, String approvalInspectionId, String reason, StorageType preferredStorageType, BigDecimal estimatedInitialCostBdt, Integer intendedStorageDays, String notes) {
            this.id=id;
            this.ownerId=ownerId;
            this.productId=productId;
            this.warehouseId=warehouseId;
            this.quantityKg=quantityKg;
            this.submittedAt=submittedAt;
            this.harvestOn=harvestOn;
            this.ownProduce=ownProduce;
            this.supplierLotReference=supplierLotReference;
            this.status=status;
            this.decidedBy=decidedBy;
            this.decidedAt=decidedAt;
            this.approvalInspectionId=approvalInspectionId;
            this.reason=reason;
            this.preferredStorageType=preferredStorageType;
            this.estimatedInitialCostBdt=estimatedInitialCostBdt;
            this.intendedStorageDays=intendedStorageDays;
            this.notes=notes;
        }
        public String getId() { return id; }
        public String getOwnerId() { return ownerId; }
        public String getProductId() { return productId; }
        public String getWarehouseId() { return warehouseId; }
        public BigDecimal getQuantityKg() { return quantityKg; }
        public Instant getSubmittedAt() { return submittedAt; }
        public LocalDate getHarvestOn() { return harvestOn; }
        public boolean isOwnProduce() { return ownProduce; }
        public String getSupplierLotReference() { return supplierLotReference; }
        public RequestStatus getStatus() { return status; }
        public String getDecidedBy() { return decidedBy; }
        public Instant getDecidedAt() { return decidedAt; }
        public String getApprovalInspectionId() { return approvalInspectionId; }
        public String getReason() { return reason; }
        public StorageType getPreferredStorageType() { return preferredStorageType; }
        public BigDecimal getEstimatedInitialCostBdt() { return estimatedInitialCostBdt; }
        public Integer getIntendedStorageDays() { return intendedStorageDays; }
        public String getNotes() { return notes; }
    }
    public static final class Inspection {
        private final String id;
        private final String requestId;
        private final String inspectorId;
        private final Role inspectorRole;
        private final Instant inspectedAt;
        private final ProductCondition condition;
        private final boolean accepted;
        private final BigDecimal temperatureCelsius;
        private final BigDecimal receivedKg;
        private final String notes;
        private final String stage;
        public Inspection(String id, String requestId, String inspectorId, Role inspectorRole, Instant inspectedAt, ProductCondition condition, boolean accepted, BigDecimal temperatureCelsius, BigDecimal receivedKg, String notes, String stage) {
            this.id=id;
            this.requestId=requestId;
            this.inspectorId=inspectorId;
            this.inspectorRole=inspectorRole;
            this.inspectedAt=inspectedAt;
            this.condition=condition;
            this.accepted=accepted;
            this.temperatureCelsius=temperatureCelsius;
            this.receivedKg=receivedKg;
            this.notes=notes;
            this.stage=stage;
        }
        public String getId() { return id; }
        public String getRequestId() { return requestId; }
        public String getInspectorId() { return inspectorId; }
        public Role getInspectorRole() { return inspectorRole; }
        public Instant getInspectedAt() { return inspectedAt; }
        public ProductCondition getCondition() { return condition; }
        public boolean isAccepted() { return accepted; }
        public BigDecimal getTemperatureCelsius() { return temperatureCelsius; }
        public BigDecimal getReceivedKg() { return receivedKg; }
        public String getNotes() { return notes; }
        public String getStage() { return stage; }
    }
    public static final class Batch {
        private final String id;
        private final String depositId;
        private final String requestId;
        private final String unitId;
        private final String rateId;
        private final String inspectionId;
        private final String receivedBy;
        private final Instant depositedAt;
        private final BigDecimal originalKg;
        private final BigDecimal remainingKg;
        private final BigDecimal initialCostBdt;
        private final Instant billedUntil;
        private final LocalDate expiresOn;
        private final long version;
        public Batch(String id, String depositId, String requestId, String unitId, String rateId, String inspectionId, String receivedBy, Instant depositedAt, BigDecimal originalKg, BigDecimal remainingKg, BigDecimal initialCostBdt, Instant billedUntil, LocalDate expiresOn, long version) {
            this.id=id;
            this.depositId=depositId;
            this.requestId=requestId;
            this.unitId=unitId;
            this.rateId=rateId;
            this.inspectionId=inspectionId;
            this.receivedBy=receivedBy;
            this.depositedAt=depositedAt;
            this.originalKg=originalKg;
            this.remainingKg=remainingKg;
            this.initialCostBdt=initialCostBdt;
            this.billedUntil=billedUntil;
            this.expiresOn=expiresOn;
            this.version=version;
        }
        public String getId() { return id; }
        public String getDepositId() { return depositId; }
        public String getRequestId() { return requestId; }
        public String getUnitId() { return unitId; }
        public String getRateId() { return rateId; }
        public String getInspectionId() { return inspectionId; }
        public String getReceivedBy() { return receivedBy; }
        public Instant getDepositedAt() { return depositedAt; }
        public BigDecimal getOriginalKg() { return originalKg; }
        public BigDecimal getRemainingKg() { return remainingKg; }
        public BigDecimal getInitialCostBdt() { return initialCostBdt; }
        public Instant getBilledUntil() { return billedUntil; }
        public LocalDate getExpiresOn() { return expiresOn; }
        public long getVersion() { return version; }
    }
}
