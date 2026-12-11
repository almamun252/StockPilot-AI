package bd.edu.diu.stockpilot.infrastructure.persistence;

import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogData.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.repository.CatalogRepository;
import org.springframework.jdbc.core.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public final class JdbcCatalogRepository implements CatalogRepository {
    private final JdbcTemplate jdbc;
    private final StorageUnitFactory factory;
    public JdbcCatalogRepository(JdbcTemplate jdbc,StorageUnitFactory factory) { this.jdbc=jdbc; this.factory=factory; }
    private <T> T required(List<T> rows) {
        if (rows.isEmpty()) { throw new AccountException(AccountException.Kind.NOT_FOUND,"Catalog resource not found"); }
        return rows.get(0);
    }
    private Category mapCategory(ResultSet row,int index) throws SQLException {
        return new Category(new ProductCategory(row.getString("id"),row.getString("name")),row.getString("description"),row.getBoolean("active"));
    }
    @Override public Category category(String id) { return required(jdbc.query("SELECT * FROM product_categories WHERE id=?",this::mapCategory,id)); }
    private ProductItem mapProduct(ResultSet row,int index) throws SQLException {
        String id=row.getString("id");
        Set<StorageType> types=new HashSet<>(jdbc.query("SELECT storage_type FROM product_storage_types WHERE product_id=?",
                (rs,n)->StorageType.valueOf(rs.getString(1)),id));
        StorageConditions conditions=new StorageConditions(BigDecimal.valueOf(row.getLong("min_temperature_centi_c"),2),
                BigDecimal.valueOf(row.getLong("max_temperature_centi_c"),2),row.getBoolean("requires_airflow"));
        Product model=new Product(id,row.getString("name"),category(row.getString("category_id")).getDomain(),
                conditions,types,row.getInt("shelf_life_days"));
        return new ProductItem(model,row.getString("description"),row.getBoolean("active"));
    }
    @Override public ProductItem product(String id) { return required(jdbc.query("SELECT * FROM products WHERE id=?",this::mapProduct,id)); }
    private Facility mapWarehouse(ResultSet row,int index) throws SQLException {
        Warehouse model=new Warehouse(row.getString("id"),row.getString("operator_id"),row.getString("name"),row.getString("location"));
        // Aggregation restores existing units; their lifetime is independent of this warehouse.
        List<Unit> units=jdbc.query("SELECT * FROM storage_units WHERE warehouse_id=?",this::mapUnit,model.getId());
        for (Unit unit:units) { model.attachUnit(unit.getDomain()); }
        return new Facility(model,row.getString("description"),row.getBoolean("active"));
    }
    @Override public Facility warehouse(String id) { return required(jdbc.query("SELECT * FROM warehouses WHERE id=?",this::mapWarehouse,id)); }
    private Unit mapUnit(ResultSet row,int index) throws SQLException {
        String id=row.getString("id");
        StorageConditions conditions=new StorageConditions(BigDecimal.valueOf(row.getLong("min_temperature_centi_c"),2),
                BigDecimal.valueOf(row.getLong("max_temperature_centi_c"),2),row.getBoolean("has_airflow"));
        StorageUnit model=factory.create(id,StorageType.valueOf(row.getString("storage_type")),
                BigDecimal.valueOf(row.getLong("capacity_grams"),3),conditions);
        return new Unit(model,row.getString("code"),row.getString("warehouse_id"),row.getBoolean("active"),occupied(id));
    }
    @Override public Unit unit(String id) { return required(jdbc.query("SELECT * FROM storage_units WHERE id=?",this::mapUnit,id)); }
    private boolean tableExists(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name=?",Integer.class,table)>0;
    }
    private BigDecimal occupied(String id) {
        // No stock table exists in Phase05. If a later schema has stock, never invent empty occupancy.
        if (!tableExists("storage_batches")) { return new BigDecimal("0.000"); }
        Long grams=jdbc.queryForObject("SELECT COALESCE(SUM(remaining_grams),0) FROM storage_batches WHERE storage_unit_id=?",Long.class,id);
        long owned = tableExists("owned_inventory") ? jdbc.queryForObject("SELECT COALESCE(SUM(remaining_grams),0) FROM owned_inventory WHERE unit_id=?",Long.class,id) : 0L;
        return BigDecimal.valueOf(Math.addExact(Objects.requireNonNull(grams),owned),3);
    }
    @Override public boolean ownedBy(String warehouseId,String userId) {
        return warehouseId!=null && tableExists("warehouse_ownership") && jdbc.queryForObject("SELECT COUNT(*) FROM warehouse_ownership o JOIN warehouse_assignments a ON a.warehouse_id=o.warehouse_id AND a.user_id=o.owner_id WHERE o.warehouse_id=? AND o.owner_id=?",Integer.class,warehouseId,userId)>0;
    }
    @Override public boolean unitHasHistory(String id) {
        return tableExists("owned_inventory") && jdbc.queryForObject("SELECT COUNT(*) FROM owned_inventory WHERE unit_id=?",Long.class,id)>0 || tableExists("storage_batches") && jdbc.queryForObject("SELECT COUNT(*) FROM storage_batches WHERE storage_unit_id=?",Long.class,id)>0;
    }
    @Override public boolean productHasHistory(String id) {
        return tableExists("owned_inventory") && jdbc.queryForObject("SELECT COUNT(*) FROM owned_inventory WHERE product_id=?",Long.class,id)>0 || tableExists("storage_requests") && jdbc.queryForObject("SELECT COUNT(*) FROM storage_requests WHERE product_id=?",Long.class,id)>0;
    }
    private <T> CatalogPage<T> page(String table,CatalogFilter filter,RowMapper<T> mapper,String nameColumn) {
        // Table and sort fragments are private server constants, never client SQL.
        StringBuilder where=new StringBuilder(" WHERE 1=1");
        List<Object> args=new ArrayList<>();
        if (!filter.getQuery().isBlank()) { where.append(" AND instr(lower("+nameColumn+"),lower(?))>0"); args.add(filter.getQuery()); }
        if (filter.getActive()!=null) { where.append(" AND active=?"); args.add(filter.getActive() ? 1 : 0); }
        if (table.equals("products")) {
            if (filter.getCategoryId()!=null) { where.append(" AND category_id=?"); args.add(filter.getCategoryId()); }
            if (filter.getType()!=null) { where.append(" AND EXISTS(SELECT 1 FROM product_storage_types t WHERE t.product_id=products.id AND t.storage_type=?)"); args.add(filter.getType().name()); }
            if (Boolean.TRUE.equals(filter.getActive())) { where.append(" AND EXISTS(SELECT 1 FROM product_categories c WHERE c.id=products.category_id AND c.active=1)"); }
        }
        if (table.equals("storage_units")) {
            if (filter.getWarehouseId()!=null) { where.append(" AND warehouse_id=?"); args.add(filter.getWarehouseId()); }
            if (filter.getType()!=null) { where.append(" AND storage_type=?"); args.add(filter.getType().name()); }
            if (Boolean.TRUE.equals(filter.getActive())) { where.append(" AND (warehouse_id IS NULL OR EXISTS(SELECT 1 FROM warehouses w WHERE w.id=storage_units.warehouse_id AND w.active=1))"); }
        }
        String order=switch(filter.getSort()) {
            case "id" -> "id";
            case "code" -> { if (!table.equals("storage_units")) { throw new IllegalArgumentException("code sort applies only to storage units"); } yield "code COLLATE NOCASE"; }
            case "capacityKg" -> { if (!table.equals("storage_units")) { throw new IllegalArgumentException("capacity sort applies only to storage units"); } yield "capacity_grams"; }
            default -> nameColumn+" COLLATE NOCASE";
        };
        Long count=jdbc.queryForObject("SELECT COUNT(*) FROM "+table+where,Long.class,args.toArray());
        args.add(filter.getSize()); args.add(Math.multiplyExact(filter.getPage(),filter.getSize()));
        List<T> rows=jdbc.query("SELECT * FROM "+table+where+" ORDER BY "+order+",id LIMIT ? OFFSET ?",mapper,args.toArray());
        return new CatalogPage<>(rows,filter.getPage(),filter.getSize(),Objects.requireNonNull(count));
    }
    @Override public CatalogPage<Category> categories(CatalogFilter f) { return page("product_categories",f,this::mapCategory,"name"); }
    @Override public CatalogPage<ProductItem> products(CatalogFilter f) { return page("products",f,this::mapProduct,"name"); }
    @Override public CatalogPage<Facility> warehouses(CatalogFilter f) { return page("warehouses",f,this::mapWarehouse,"name"); }
    @Override public CatalogPage<Unit> units(CatalogFilter f) { return page("storage_units",f,this::mapUnit,"code"); }

    @Override public void saveCategory(Category item,boolean create) {
        if (create) { jdbc.update("INSERT INTO product_categories(id,name,description,active) VALUES (?,?,?,?)",item.getDomain().getId(),item.getDomain().getName(),item.getDescription(),item.isActive()); }
        else { jdbc.update("UPDATE product_categories SET name=?,description=?,active=? WHERE id=?",item.getDomain().getName(),item.getDescription(),item.isActive(),item.getDomain().getId()); }
    }
    @Override public void saveProduct(ProductItem item,boolean create) {
        Product p=item.getDomain(); StorageConditions c=p.getRequirements();
        if (create) { jdbc.update("INSERT INTO products(id,category_id,name,shelf_life_days,min_temperature_centi_c,max_temperature_centi_c,requires_airflow,description,active) VALUES (?,?,?,?,?,?,?,?,?)",
                p.getId(),p.getCategory().getId(),p.getName(),p.getShelfLifeDays(),centi(c.getMinimumCelsius()),centi(c.getMaximumCelsius()),c.hasAirflow(),item.getDescription(),item.isActive()); }
        else { jdbc.update("UPDATE products SET category_id=?,name=?,shelf_life_days=?,min_temperature_centi_c=?,max_temperature_centi_c=?,requires_airflow=?,description=?,active=? WHERE id=?",
                p.getCategory().getId(),p.getName(),p.getShelfLifeDays(),centi(c.getMinimumCelsius()),centi(c.getMaximumCelsius()),c.hasAirflow(),item.getDescription(),item.isActive(),p.getId());
            jdbc.update("DELETE FROM product_storage_types WHERE product_id=?",p.getId()); }
        for (StorageType type:StorageType.values()) { if (p.allows(type)) { jdbc.update("INSERT INTO product_storage_types VALUES (?,?)",p.getId(),type.name()); } }
    }
    @Override public void saveWarehouse(Facility item,boolean create) {
        Warehouse w=item.getDomain();
        if (create) { jdbc.update("INSERT INTO warehouses(id,operator_id,name,location,description,active) VALUES (?,?,?,?,?,?)",w.getId(),w.getOperatorId(),w.getName(),w.getLocation(),item.getDescription(),item.isActive()); }
        else { jdbc.update("UPDATE warehouses SET name=?,location=?,description=?,active=? WHERE id=?",w.getName(),w.getLocation(),item.getDescription(),item.isActive(),w.getId()); }
    }
    @Override public void saveUnit(Unit item,boolean create) {
        StorageUnit u=item.getDomain(); StorageConditions c=u.getConditions();
        if (create) { jdbc.update("INSERT INTO storage_units(id,warehouse_id,code,storage_type,capacity_grams,active,min_temperature_centi_c,max_temperature_centi_c,has_airflow) VALUES (?,?,?,?,?,?,?,?,?)",
                u.getId(),item.getWarehouseId(),item.getCode(),u.getStorageType().name(),grams(u.getCapacityKg()),item.isActive(),centi(c.getMinimumCelsius()),centi(c.getMaximumCelsius()),c.hasAirflow()); }
        else { jdbc.update("UPDATE storage_units SET code=?,capacity_grams=?,active=?,min_temperature_centi_c=?,max_temperature_centi_c=?,has_airflow=? WHERE id=?",
                item.getCode(),grams(u.getCapacityKg()),item.isActive(),centi(c.getMinimumCelsius()),centi(c.getMaximumCelsius()),c.hasAirflow(),u.getId()); }
    }
    private long centi(BigDecimal value) { return value.movePointRight(2).longValueExact(); }
    private long grams(BigDecimal value) { return value.movePointRight(3).longValueExact(); }
    @Override public void assignUnit(String unitId,String warehouseId) { jdbc.update("UPDATE storage_units SET warehouse_id=? WHERE id=?",warehouseId,unitId); }
    @Override public boolean assigned(String warehouseId,String userId) { return jdbc.queryForObject("SELECT COUNT(*) FROM warehouse_assignments WHERE warehouse_id=? AND user_id=?",Integer.class,warehouseId,userId)>0; }
    @Override public void assignUser(String warehouseId,String userId,boolean assign) {
        if (assign) { jdbc.update("INSERT INTO warehouse_assignments VALUES (?,?) ON CONFLICT DO NOTHING",warehouseId,userId); }
        else { jdbc.update("DELETE FROM warehouse_assignments WHERE warehouse_id=? AND user_id=?",warehouseId,userId); }
    }
    @Override public List<StorageRate> rates(String id) {
        return jdbc.query("SELECT * FROM storage_rates WHERE storage_unit_id=? ORDER BY effective_from DESC",
                (r,n)->new StorageRate(r.getString("id"),id,Instant.parse(r.getString("effective_from")),BillingPeriod.valueOf(r.getString("period")),
                        BigDecimal.valueOf(r.getLong("base_micros_per_kg"),6),BigDecimal.valueOf(r.getLong("energy_micros_per_kg"),6),
                        BigDecimal.valueOf(r.getLong("ventilation_micros_per_kg"),6)),id);
    }
    @Override public void addRate(StorageRate r) {
        jdbc.update("INSERT INTO storage_rates(id,storage_unit_id,effective_from,period,base_micros_per_kg,energy_micros_per_kg,ventilation_micros_per_kg) VALUES (?,?,?,?,?,?,?)",
                r.getId(),r.getUnitId(),r.getEffectiveFrom().toString(),r.getPeriod().name(),r.getBaseRate().movePointRight(6).longValueExact(),
                r.getEnergyRate().movePointRight(6).longValueExact(),r.getVentilationRate().movePointRight(6).longValueExact());
    }
    @Override public void saveReceipt(String actor,String operation,String key,String hash,String result,Instant at) {
        jdbc.update("INSERT INTO idempotency_requests VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),actor,operation,key,hash,"CATALOG",result,at.toString());
    }
    @Override public void audit(String actor,String operation,String entity,String id,Instant at) {
        jdbc.update("INSERT INTO audit_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),actor,operation,entity,id,
                at.toString(),UUID.randomUUID().toString(),"Catalog configuration changed");
    }
}
