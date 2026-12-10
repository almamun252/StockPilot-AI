package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.product.Product;
import java.math.BigDecimal;

public final class VentilatedStorage extends StorageUnit {
    public VentilatedStorage(String id, BigDecimal capacityKg, StorageConditions conditions) {
        super(id, capacityKg, conditions);
        if (conditions.hasAirflow() != true) { throw new IllegalArgumentException("Airflow configuration does not match storage mode"); }
        
    }
    @Override
    public StorageType getStorageType() { return StorageType.VENTILATED; }
    @Override
    public boolean isCompatible(Product product) { return environmentMatches(product, true); }
    @Override
    public BigDecimal additionalRate(StorageRate rate) {
        // Overriding: this equipment selects its applicable operating-charge component.
        return rate.getVentilationRate();
    }
}

