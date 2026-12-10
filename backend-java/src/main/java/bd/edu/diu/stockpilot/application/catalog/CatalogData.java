package bd.edu.diu.stockpilot.application.catalog;

import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import java.math.BigDecimal;

/** Persistence metadata is separate from the unchanged behavioral domain models. */
public final class CatalogData {
    private CatalogData() { }
    public static final class Category {
        private final ProductCategory domain;
        private final String description;
        private final boolean active;
        public Category(ProductCategory domain, String description, boolean active) {
            this.domain = domain;
            this.description = description;
            this.active = active;
        }
        public ProductCategory getDomain() { return domain; }
        public String getDescription() { return description; }
        public boolean isActive() { return active; }
    }
    public static final class ProductItem {
        private final Product domain;
        private final String description;
        private final boolean active;
        public ProductItem(Product domain, String description, boolean active) {
            this.domain = domain;
            this.description = description;
            this.active = active;
        }
        public Product getDomain() { return domain; }
        public String getDescription() { return description; }
        public boolean isActive() { return active; }
    }
    public static final class Facility {
        private final Warehouse domain;
        private final String description;
        private final boolean active;
        public Facility(Warehouse domain, String description, boolean active) {
            this.domain = domain;
            this.description = description;
            this.active = active;
        }
        public Warehouse getDomain() { return domain; }
        public String getDescription() { return description; }
        public boolean isActive() { return active; }
    }
    public static final class Unit {
        private final StorageUnit domain;
        private final String code;
        private final String warehouseId;
        private final boolean active;
        private final BigDecimal occupiedKg;
        public Unit(StorageUnit domain, String code, String warehouseId, boolean active, BigDecimal occupiedKg) {
            this.domain = domain;
            this.code = code;
            this.warehouseId = warehouseId;
            this.active = active;
            this.occupiedKg = occupiedKg;
        }
        public StorageUnit getDomain() { return domain; }
        public String getCode() { return code; }
        public String getWarehouseId() { return warehouseId; }
        public boolean isActive() { return active; }
        public BigDecimal getOccupiedKg() { return occupiedKg; }
    }
}
