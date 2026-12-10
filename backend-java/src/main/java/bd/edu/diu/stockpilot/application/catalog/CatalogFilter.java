package bd.edu.diu.stockpilot.application.catalog;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.util.Checks;
public final class CatalogFilter {
    private final String query;
    private final String categoryId;
    private final String warehouseId;
    private final StorageType type;
    private final Boolean active;
    private final int page;
    private final int size;
    private final String sort;
    public CatalogFilter(String query,String categoryId,String warehouseId,StorageType type,Boolean active,int page,int size,String sort) {
        if (page<0 || page>1000000 || size<1 || size>100 || query!=null && query.length()>120) {
            throw new IllegalArgumentException("Invalid catalog pagination or search");
        }
        if (!java.util.Set.of("name","id","code","capacityKg").contains(sort)) { throw new IllegalArgumentException("Unsupported sort"); }
        this.query=query==null ? "" : query.strip();
        this.categoryId=categoryId==null ? null : Checks.id(categoryId);
        this.warehouseId=warehouseId==null ? null : Checks.id(warehouseId);
        this.type=type; this.active=active; this.page=page; this.size=size; this.sort=sort;
    }
    public String getQuery() { return query; }
    public String getCategoryId() { return categoryId; }
    public String getWarehouseId() { return warehouseId; }
    public StorageType getType() { return type; }
    public Boolean getActive() { return active; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public String getSort() { return sort; }
}
