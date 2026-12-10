package bd.edu.diu.stockpilot.api.dto;
import bd.edu.diu.stockpilot.domain.enums.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
/** Explicit request DTOs expose only fields permitted for each operation. */
public final class CatalogRequests {
    private CatalogRequests() { }
    public static final class Category {
        @NotBlank @Size(max=254)
        private String name;
        @Size(max=1000)
        private String description;
        @NotNull
        private Boolean active;
        public Category() { }
        public String getName() { return name; }
        public void setName(String name) { this.name=name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description=description; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active=active; }
    }
    public static final class ProductItem {
        @NotBlank @Size(max=254)
        private String name;
        @NotBlank
        private String categoryId;
        @Size(max=1000)
        private String description;
        @NotBlank
        private String measurementUnit;
        @NotNull @Positive
        private Integer shelfLifeDays;
        @NotNull
        private BigDecimal minimumCelsius;
        @NotNull
        private BigDecimal maximumCelsius;
        @NotNull
        private Boolean requiresAirflow;
        @NotEmpty
        private Set<@NotNull StorageType> allowedStorageTypes;
        @NotNull
        private Boolean active;
        public ProductItem() { }
        public String getName() { return name; }
        public void setName(String name) { this.name=name; }
        public String getCategoryId() { return categoryId; }
        public void setCategoryId(String categoryId) { this.categoryId=categoryId; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description=description; }
        public String getMeasurementUnit() { return measurementUnit; }
        public void setMeasurementUnit(String measurementUnit) { this.measurementUnit=measurementUnit; }
        public Integer getShelfLifeDays() { return shelfLifeDays; }
        public void setShelfLifeDays(Integer shelfLifeDays) { this.shelfLifeDays=shelfLifeDays; }
        public BigDecimal getMinimumCelsius() { return minimumCelsius; }
        public void setMinimumCelsius(BigDecimal minimumCelsius) { this.minimumCelsius=minimumCelsius; }
        public BigDecimal getMaximumCelsius() { return maximumCelsius; }
        public void setMaximumCelsius(BigDecimal maximumCelsius) { this.maximumCelsius=maximumCelsius; }
        public Boolean getRequiresAirflow() { return requiresAirflow; }
        public void setRequiresAirflow(Boolean requiresAirflow) { this.requiresAirflow=requiresAirflow; }
        public Set<@NotNull StorageType> getAllowedStorageTypes() { return allowedStorageTypes; }
        public void setAllowedStorageTypes(Set<@NotNull StorageType> allowedStorageTypes) { this.allowedStorageTypes=allowedStorageTypes; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active=active; }
    }
    public static final class Facility {
        @NotBlank
        private String operatorId;
        @NotBlank @Size(max=254)
        private String name;
        @NotBlank @Size(max=254)
        private String location;
        @Size(max=1000)
        private String description;
        @NotNull
        private Boolean active;
        public Facility() { }
        public String getOperatorId() { return operatorId; }
        public void setOperatorId(String operatorId) { this.operatorId=operatorId; }
        public String getName() { return name; }
        public void setName(String name) { this.name=name; }
        public String getLocation() { return location; }
        public void setLocation(String location) { this.location=location; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description=description; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active=active; }
    }
    public static final class Unit {
        @NotBlank @Size(max=254)
        private String code;
        @NotNull
        private StorageType storageType;
        @NotNull @Positive
        private BigDecimal capacityKg;
        
        private String warehouseId;
        @NotNull
        private BigDecimal minimumCelsius;
        @NotNull
        private BigDecimal maximumCelsius;
        @NotNull
        private Boolean hasAirflow;
        @NotNull
        private Boolean active;
        public Unit() { }
        public String getCode() { return code; }
        public void setCode(String code) { this.code=code; }
        public StorageType getStorageType() { return storageType; }
        public void setStorageType(StorageType storageType) { this.storageType=storageType; }
        public BigDecimal getCapacityKg() { return capacityKg; }
        public void setCapacityKg(BigDecimal capacityKg) { this.capacityKg=capacityKg; }
        public String getWarehouseId() { return warehouseId; }
        public void setWarehouseId(String warehouseId) { this.warehouseId=warehouseId; }
        public BigDecimal getMinimumCelsius() { return minimumCelsius; }
        public void setMinimumCelsius(BigDecimal minimumCelsius) { this.minimumCelsius=minimumCelsius; }
        public BigDecimal getMaximumCelsius() { return maximumCelsius; }
        public void setMaximumCelsius(BigDecimal maximumCelsius) { this.maximumCelsius=maximumCelsius; }
        public Boolean getHasAirflow() { return hasAirflow; }
        public void setHasAirflow(Boolean hasAirflow) { this.hasAirflow=hasAirflow; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active=active; }
    }
    public static final class Rate {
        @NotNull
        private Instant effectiveFrom;
        @NotNull
        private BillingPeriod period;
        @NotNull @PositiveOrZero
        private BigDecimal baseRate;
        @NotNull @PositiveOrZero
        private BigDecimal energyRate;
        @NotNull @PositiveOrZero
        private BigDecimal ventilationRate;
        public Rate() { }
        public Instant getEffectiveFrom() { return effectiveFrom; }
        public void setEffectiveFrom(Instant effectiveFrom) { this.effectiveFrom=effectiveFrom; }
        public BillingPeriod getPeriod() { return period; }
        public void setPeriod(BillingPeriod period) { this.period=period; }
        public BigDecimal getBaseRate() { return baseRate; }
        public void setBaseRate(BigDecimal baseRate) { this.baseRate=baseRate; }
        public BigDecimal getEnergyRate() { return energyRate; }
        public void setEnergyRate(BigDecimal energyRate) { this.energyRate=energyRate; }
        public BigDecimal getVentilationRate() { return ventilationRate; }
        public void setVentilationRate(BigDecimal ventilationRate) { this.ventilationRate=ventilationRate; }
    }
    public static final class Status {
        @NotNull
        private Boolean active;
        public Status() { }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active=active; }
    }
    public static final class Assignment {
        
        private String warehouseId;
        public Assignment() { }
        public String getWarehouseId() { return warehouseId; }
        public void setWarehouseId(String warehouseId) { this.warehouseId=warehouseId; }
    }
    public static final class StaffAssignment {
        @NotBlank
        private String userId;
        public StaffAssignment() { }
        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId=userId; }
    }
}
