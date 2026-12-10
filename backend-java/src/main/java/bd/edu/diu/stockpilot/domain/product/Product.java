package bd.edu.diu.stockpilot.domain.product;

import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.storage.StorageConditions;
import bd.edu.diu.stockpilot.util.Checks;
import java.util.Objects;
import java.util.Set;

public final class Product {
    private final String id;
    private final String name;
    private final ProductCategory category;
    private final StorageConditions requirements;
    private final Set<StorageType> allowedStorageTypes;
    private final int shelfLifeDays;

    public Product(String id, String name, ProductCategory category, StorageConditions requirements,
                   Set<StorageType> allowedStorageTypes, int shelfLifeDays) {
        this.id = Checks.id(id);
        this.name = Checks.text(name, "Product name");
        this.category = Objects.requireNonNull(category);
        this.requirements = Objects.requireNonNull(requirements);
        this.allowedStorageTypes = Set.copyOf(allowedStorageTypes);
        if (this.allowedStorageTypes.isEmpty() || shelfLifeDays <= 0) {
            throw new IllegalArgumentException("Product needs storage modes and positive configured shelf life");
        }
        this.shelfLifeDays = shelfLifeDays;
    }
    public boolean allows(StorageType type) { return allowedStorageTypes.contains(type); }
    public String getId() { return id; }
    public String getName() { return name; }
    public ProductCategory getCategory() { return category; }
    public StorageConditions getRequirements() { return requirements; }
    public int getShelfLifeDays() { return shelfLifeDays; }
}

