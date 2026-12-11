package bd.edu.diu.stockpilot.api.dto;
import jakarta.validation.constraints.*;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import java.math.BigDecimal;
import java.time.LocalDate;
/** Explicit allowlists: callers never supply derived balances or source ownership. */
public final class MarketRequests {
    private MarketRequests() { }
    public static final class Location {
        @NotBlank private String name;
        @NotBlank private String location;
        @NotBlank private String district;
        public Location() { }
        public String getName() { return name; }
        public void setName(String name) { this.name=name; }
        public String getLocation() { return location; }
        public void setLocation(String location) { this.location=location; }
        public String getDistrict() { return district; }
        public void setDistrict(String district) { this.district=district; }
    }
    public static final class Observation {
        @NotBlank private String productId;
        @NotBlank private String marketId;
        @NotBlank private String priceType;
        @NotNull private DataProvenance provenance;
        @NotNull private LocalDate observedOn;
        @NotNull @Positive private BigDecimal priceBdt;
        @NotBlank private String unit;
        @NotBlank private String source;
        @NotBlank private String sourceReference;
        @NotNull private Boolean verified;
        public Observation() { }
        public String getProductId() { return productId; }
        public void setProductId(String productId) { this.productId=productId; }
        public String getMarketId() { return marketId; }
        public void setMarketId(String marketId) { this.marketId=marketId; }
        public String getPriceType() { return priceType; }
        public void setPriceType(String priceType) { this.priceType=priceType; }
        public DataProvenance getProvenance() { return provenance; }
        public void setProvenance(DataProvenance provenance) { this.provenance=provenance; }
        public LocalDate getObservedOn() { return observedOn; }
        public void setObservedOn(LocalDate observedOn) { this.observedOn=observedOn; }
        public BigDecimal getPriceBdt() { return priceBdt; }
        public void setPriceBdt(BigDecimal priceBdt) { this.priceBdt=priceBdt; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit=unit; }
        public String getSource() { return source; }
        public void setSource(String source) { this.source=source; }
        public String getSourceReference() { return sourceReference; }
        public void setSourceReference(String sourceReference) { this.sourceReference=sourceReference; }
        public Boolean getVerified() { return verified; }
        public void setVerified(Boolean verified) { this.verified=verified; }
    }
    public static final class Retraction {
        @NotBlank private String reason;
        public Retraction() { }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason=reason; }
    }
    public static final class Forecast {
        @NotBlank private String productId;
        @NotBlank private String marketId;
        @NotBlank private String priceType;
        @NotNull private DataProvenance provenance;
        @NotNull private LocalDate cutoff;
        @NotNull @Min(7) @Max(30) private Integer horizonDays;
        @NotNull @Min(3) @Max(365) private Integer windowDays;
        @NotBlank private String algorithm;
        @NotNull private BigDecimal maximumRatio;
        public Forecast() { }
        public String getProductId() { return productId; }
        public void setProductId(String productId) { this.productId=productId; }
        public String getMarketId() { return marketId; }
        public void setMarketId(String marketId) { this.marketId=marketId; }
        public String getPriceType() { return priceType; }
        public void setPriceType(String priceType) { this.priceType=priceType; }
        public DataProvenance getProvenance() { return provenance; }
        public void setProvenance(DataProvenance provenance) { this.provenance=provenance; }
        public LocalDate getCutoff() { return cutoff; }
        public void setCutoff(LocalDate cutoff) { this.cutoff=cutoff; }
        public Integer getHorizonDays() { return horizonDays; }
        public void setHorizonDays(Integer horizonDays) { this.horizonDays=horizonDays; }
        public Integer getWindowDays() { return windowDays; }
        public void setWindowDays(Integer windowDays) { this.windowDays=windowDays; }
        public String getAlgorithm() { return algorithm; }
        public void setAlgorithm(String algorithm) { this.algorithm=algorithm; }
        public BigDecimal getMaximumRatio() { return maximumRatio; }
        public void setMaximumRatio(BigDecimal maximumRatio) { this.maximumRatio=maximumRatio; }
    }
    public static final class Projection {
        @NotBlank private String forecastId;
         private BigDecimal transportBdt;
         private BigDecimal handlingBdt;
         private BigDecimal otherCostBdt;
         private Integer maxQualityAgeHours;
         private Integer maxMarketAgeDays;
        public Projection() { }
        public String getForecastId() { return forecastId; }
        public void setForecastId(String forecastId) { this.forecastId=forecastId; }
        public BigDecimal getTransportBdt() { return transportBdt; }
        public void setTransportBdt(BigDecimal transportBdt) { this.transportBdt=transportBdt; }
        public BigDecimal getHandlingBdt() { return handlingBdt; }
        public void setHandlingBdt(BigDecimal handlingBdt) { this.handlingBdt=handlingBdt; }
        public BigDecimal getOtherCostBdt() { return otherCostBdt; }
        public void setOtherCostBdt(BigDecimal otherCostBdt) { this.otherCostBdt=otherCostBdt; }
        public Integer getMaxQualityAgeHours() { return maxQualityAgeHours; }
        public void setMaxQualityAgeHours(Integer maxQualityAgeHours) { this.maxQualityAgeHours=maxQualityAgeHours; }
        public Integer getMaxMarketAgeDays() { return maxMarketAgeDays; }
        public void setMaxMarketAgeDays(Integer maxMarketAgeDays) { this.maxMarketAgeDays=maxMarketAgeDays; }
    }
}
