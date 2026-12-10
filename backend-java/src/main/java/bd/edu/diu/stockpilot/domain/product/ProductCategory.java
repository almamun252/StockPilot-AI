package bd.edu.diu.stockpilot.domain.product;

import bd.edu.diu.stockpilot.util.Checks;

public final class ProductCategory {
    private final String id;
    private final String name;
    public ProductCategory(String id, String name) {
        this.id = Checks.id(id);
        this.name = Checks.text(name, "Category name");
    }
    public String getId() { return id; }
    public String getName() { return name; }
}

