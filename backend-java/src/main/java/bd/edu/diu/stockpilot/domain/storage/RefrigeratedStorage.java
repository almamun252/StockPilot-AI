package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.product.Product;
import java.math.BigDecimal;

public final class RefrigeratedStorage extends StorageUnit {
    public RefrigeratedStorage(String id, BigDecimal capacityKg, StorageConditions conditions) {
        super(id, capacityKg, conditions);
        if (conditions.hasAirflow() != false) { throw new IllegalArgumentException("Airflow configuration does not match storage mode"); }
        if (conditions.getMinimumCelsius().signum() < 0) { throw new IllegalArgumentException("Refrigerated mode needs a configured nonfreezing range"); }
    }
    @Override
    public StorageType getStorageType() { return StorageType.REFRIGERATED; }
    @Override
    public boolean isCompatible(Product product) { return environmentMatches(product, false); }
    @Override
    public BigDecimal additionalRate(StorageRate rate) {
        // Overriding: this equipment selects its applicable operating-charge component.
        return rate.getEnergyRate();
    }
}

