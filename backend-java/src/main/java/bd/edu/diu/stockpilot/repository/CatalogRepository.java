package bd.edu.diu.stockpilot.repository;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogData.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import java.time.Instant;
import java.util.List;
public interface CatalogRepository {
    Category category(String id);
    ProductItem product(String id);
    Facility warehouse(String id);
    Unit unit(String id);
    CatalogPage<Category> categories(CatalogFilter filter);
    CatalogPage<ProductItem> products(CatalogFilter filter);
    CatalogPage<Facility> warehouses(CatalogFilter filter);
    CatalogPage<Unit> units(CatalogFilter filter);
    void saveCategory(Category category,boolean create);
    void saveProduct(ProductItem product,boolean create);
    void saveWarehouse(Facility warehouse,boolean create);
    void saveUnit(Unit unit,boolean create);
    void assignUnit(String unitId,String warehouseId);
    default boolean ownedBy(String warehouseId,String userId) { return false; }
    boolean assigned(String warehouseId,String userId);
    void assignUser(String warehouseId,String userId,boolean assign);
    List<StorageRate> rates(String unitId);
    void addRate(StorageRate rate);
    boolean productHasHistory(String productId);
    boolean unitHasHistory(String unitId);
    void saveReceipt(String actorId,String operation,String key,String hash,String resultId,Instant at);
    void audit(String actorId,String operation,String entityType,String entityId,Instant at);
}
