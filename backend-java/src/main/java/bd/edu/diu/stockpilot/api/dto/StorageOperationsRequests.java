package bd.edu.diu.stockpilot.api.dto;
import bd.edu.diu.stockpilot.domain.enums.ProductCondition;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
public final class StorageOperationsRequests {
    private StorageOperationsRequests() { }
    public static final class Run {
        @NotBlank private String warehouseId;
        @NotNull private Instant cutoff;
        public Run() { }
        public String getWarehouseId() { return warehouseId; }
        public void setWarehouseId(String warehouseId) { this.warehouseId=warehouseId; }
        public Instant getCutoff() { return cutoff; }
        public void setCutoff(Instant cutoff) { this.cutoff=cutoff; }
    }
    public static final class Draft {
        @NotBlank private String ownerId;
        @NotBlank private String warehouseId;
        public Draft() { }
        public String getOwnerId() { return ownerId; }
        public void setOwnerId(String ownerId) { this.ownerId=ownerId; }
        public String getWarehouseId() { return warehouseId; }
        public void setWarehouseId(String warehouseId) { this.warehouseId=warehouseId; }
    }
    public static final class Handling {
        @NotBlank @Size(max=254) private String description;
        @NotNull @PositiveOrZero private BigDecimal handlingAmountBdt;
        public Handling() { }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description=description; }
        public BigDecimal getHandlingAmountBdt() { return handlingAmountBdt; }
        public void setHandlingAmountBdt(BigDecimal handlingAmountBdt) { this.handlingAmountBdt=handlingAmountBdt; }
    }
    public static final class Payment {
        @NotNull @Positive private BigDecimal amountBdt;
        @NotBlank @Size(max=254) private String receiptReference;
        public Payment() { }
        public BigDecimal getAmountBdt() { return amountBdt; }
        public void setAmountBdt(BigDecimal amountBdt) { this.amountBdt=amountBdt; }
        public String getReceiptReference() { return receiptReference; }
        public void setReceiptReference(String receiptReference) { this.receiptReference=receiptReference; }
    }
    public static final class Quality {
        @NotNull private ProductCondition condition;
        @NotNull private BigDecimal temperatureCelsius;
        @NotNull @PositiveOrZero private Integer remainingShelfDays;
        @NotNull @PositiveOrZero private BigDecimal observedDamagedKg;
         private LocalDate reviewOn;
        @NotBlank @Size(max=254) private String notes;
        public Quality() { }
        public ProductCondition getCondition() { return condition; }
        public void setCondition(ProductCondition condition) { this.condition=condition; }
        public BigDecimal getTemperatureCelsius() { return temperatureCelsius; }
        public void setTemperatureCelsius(BigDecimal temperatureCelsius) { this.temperatureCelsius=temperatureCelsius; }
        public Integer getRemainingShelfDays() { return remainingShelfDays; }
        public void setRemainingShelfDays(Integer remainingShelfDays) { this.remainingShelfDays=remainingShelfDays; }
        public BigDecimal getObservedDamagedKg() { return observedDamagedKg; }
        public void setObservedDamagedKg(BigDecimal observedDamagedKg) { this.observedDamagedKg=observedDamagedKg; }
        public LocalDate getReviewOn() { return reviewOn; }
        public void setReviewOn(LocalDate reviewOn) { this.reviewOn=reviewOn; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes=notes; }
    }
}
