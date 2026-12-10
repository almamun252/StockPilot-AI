package bd.edu.diu.stockpilot.api.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
/** Explicit DTO allowlists never accept a customer identity or derived cost. */
public final class WithdrawalSalesRequests {
    private WithdrawalSalesRequests() { }
    public static final class Withdrawal {
        @NotBlank private String batchId;
        @NotNull @Positive private BigDecimal quantityKg;
        public Withdrawal() { }
        public String getBatchId() { return batchId; }
        public void setBatchId(String batchId) { this.batchId=batchId; }
        public BigDecimal getQuantityKg() { return quantityKg; }
        public void setQuantityKg(BigDecimal quantityKg) { this.quantityKg=quantityKg; }
    }
    public static final class Decision {
        @NotBlank @Size(max=254) private String reason;
        public Decision() { }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason=reason; }
    }
    public static final class Release {
        @NotNull @Positive private BigDecimal quantityKg;
        public Release() { }
        public BigDecimal getQuantityKg() { return quantityKg; }
        public void setQuantityKg(BigDecimal quantityKg) { this.quantityKg=quantityKg; }
    }
    public static final class Intent {
        @NotNull @PositiveOrZero private BigDecimal revenueBdt;
        @NotNull @PositiveOrZero private BigDecimal transportBdt;
        @NotNull @PositiveOrZero private BigDecimal otherCostBdt;
        @NotBlank @Size(max=254) private String buyerReference;
        public Intent() { }
        public BigDecimal getRevenueBdt() { return revenueBdt; }
        public void setRevenueBdt(BigDecimal revenueBdt) { this.revenueBdt=revenueBdt; }
        public BigDecimal getTransportBdt() { return transportBdt; }
        public void setTransportBdt(BigDecimal transportBdt) { this.transportBdt=transportBdt; }
        public BigDecimal getOtherCostBdt() { return otherCostBdt; }
        public void setOtherCostBdt(BigDecimal otherCostBdt) { this.otherCostBdt=otherCostBdt; }
        public String getBuyerReference() { return buyerReference; }
        public void setBuyerReference(String buyerReference) { this.buyerReference=buyerReference; }
    }
    public static final class Sale {
        @NotBlank private String releaseId;
        @NotNull @Positive private BigDecimal quantityKg;
        @NotNull @PositiveOrZero private BigDecimal revenueBdt;
        @NotNull @PositiveOrZero private BigDecimal transportBdt;
        @NotNull @PositiveOrZero private BigDecimal otherCostBdt;
        @NotBlank @Size(max=254) private String buyerReference;
        @NotNull private Instant soldAt;
        public Sale() { }
        public String getReleaseId() { return releaseId; }
        public void setReleaseId(String releaseId) { this.releaseId=releaseId; }
        public BigDecimal getQuantityKg() { return quantityKg; }
        public void setQuantityKg(BigDecimal quantityKg) { this.quantityKg=quantityKg; }
        public BigDecimal getRevenueBdt() { return revenueBdt; }
        public void setRevenueBdt(BigDecimal revenueBdt) { this.revenueBdt=revenueBdt; }
        public BigDecimal getTransportBdt() { return transportBdt; }
        public void setTransportBdt(BigDecimal transportBdt) { this.transportBdt=transportBdt; }
        public BigDecimal getOtherCostBdt() { return otherCostBdt; }
        public void setOtherCostBdt(BigDecimal otherCostBdt) { this.otherCostBdt=otherCostBdt; }
        public String getBuyerReference() { return buyerReference; }
        public void setBuyerReference(String buyerReference) { this.buyerReference=buyerReference; }
        public Instant getSoldAt() { return soldAt; }
        public void setSoldAt(Instant soldAt) { this.soldAt=soldAt; }
    }
}
