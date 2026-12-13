package bd.edu.diu.stockpilot.api.dto;
import bd.edu.diu.stockpilot.domain.enums.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
/** No client-selected owner, operator, status, timestamp or stock balance field is accepted. */
public final class IntakeRequests {
    private IntakeRequests() { }
    public static final class Request {
        @NotBlank
        private String productId;
        @NotBlank
        private String warehouseId;
        @NotNull @Positive
        private BigDecimal quantityKg;
        
        private LocalDate harvestOn;
        
        private Boolean ownProduce;
        @Size(max=254)
        private String supplierLotReference;
        
        private StorageType preferredStorageType;
        @PositiveOrZero
        private BigDecimal estimatedInitialCostBdt;
        @Min(1) @Max(3650)
        private Integer intendedStorageDays;
        @Size(max=1000)
        private String notes;
        public Request() { }
        public String getProductId() { return productId; }
        public void setProductId(String productId) { this.productId=productId; }
        public String getWarehouseId() { return warehouseId; }
        public void setWarehouseId(String warehouseId) { this.warehouseId=warehouseId; }
        public BigDecimal getQuantityKg() { return quantityKg; }
        public void setQuantityKg(BigDecimal quantityKg) { this.quantityKg=quantityKg; }
        public LocalDate getHarvestOn() { return harvestOn; }
        public void setHarvestOn(LocalDate harvestOn) { this.harvestOn=harvestOn; }
        public Boolean getOwnProduce() { return ownProduce; }
        public void setOwnProduce(Boolean ownProduce) { this.ownProduce=ownProduce; }
        public String getSupplierLotReference() { return supplierLotReference; }
        public void setSupplierLotReference(String supplierLotReference) { this.supplierLotReference=supplierLotReference; }
        public StorageType getPreferredStorageType() { return preferredStorageType; }
        public void setPreferredStorageType(StorageType preferredStorageType) { this.preferredStorageType=preferredStorageType; }
        public BigDecimal getEstimatedInitialCostBdt() { return estimatedInitialCostBdt; }
        public void setEstimatedInitialCostBdt(BigDecimal estimatedInitialCostBdt) { this.estimatedInitialCostBdt=estimatedInitialCostBdt; }
        public Integer getIntendedStorageDays() { return intendedStorageDays; }
        public void setIntendedStorageDays(Integer intendedStorageDays) { this.intendedStorageDays=intendedStorageDays; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes=notes; }
    }
    public static final class Inspection {
        @NotNull @Positive
        private BigDecimal receivedKg;
        @NotNull
        private ProductCondition condition;
        @NotNull
        private Boolean accepted;
        @NotNull
        private BigDecimal temperatureCelsius;
        @NotBlank @Size(max=254)
        private String notes;
        @Size(max=50)
        private String packagingCondition;
        public String getPackagingCondition() { return packagingCondition; }
        public void setPackagingCondition(String packagingCondition) { this.packagingCondition=packagingCondition; }
        public Inspection() { }
        public BigDecimal getReceivedKg() { return receivedKg; }
        public void setReceivedKg(BigDecimal receivedKg) { this.receivedKg=receivedKg; }
        public ProductCondition getCondition() { return condition; }
        public void setCondition(ProductCondition condition) { this.condition=condition; }
        public Boolean getAccepted() { return accepted; }
        public void setAccepted(Boolean accepted) { this.accepted=accepted; }
        public BigDecimal getTemperatureCelsius() { return temperatureCelsius; }
        public void setTemperatureCelsius(BigDecimal temperatureCelsius) { this.temperatureCelsius=temperatureCelsius; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes=notes; }
    }
    public static final class Decision {
        @NotNull
        private Boolean approve;
        @NotBlank @Size(max=254)
        private String reason;
        public Decision() { }
        public Boolean getApprove() { return approve; }
        public void setApprove(Boolean approve) { this.approve=approve; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason=reason; }
    }
    public static final class Cancellation {
        @NotBlank @Size(max=254)
        private String reason;
        public Cancellation() { }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason=reason; }
    }
    public static final class Deposit {
        @NotBlank
        private String requestId;
        @NotBlank
        private String unitId;
        @NotNull @Positive
        private BigDecimal acceptedKg;
        @NotNull @PositiveOrZero
        private BigDecimal initialCostBdt;
        @NotNull
        private LocalDate expiresOn;
        public Deposit() { }
        public String getRequestId() { return requestId; }
        public void setRequestId(String requestId) { this.requestId=requestId; }
        public String getUnitId() { return unitId; }
        public void setUnitId(String unitId) { this.unitId=unitId; }
        public BigDecimal getAcceptedKg() { return acceptedKg; }
        public void setAcceptedKg(BigDecimal acceptedKg) { this.acceptedKg=acceptedKg; }
        public BigDecimal getInitialCostBdt() { return initialCostBdt; }
        public void setInitialCostBdt(BigDecimal initialCostBdt) { this.initialCostBdt=initialCostBdt; }
        public LocalDate getExpiresOn() { return expiresOn; }
        public void setExpiresOn(LocalDate expiresOn) { this.expiresOn=expiresOn; }
    }
}
