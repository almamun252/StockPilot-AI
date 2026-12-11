package bd.edu.diu.stockpilot.application.catalog;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogData.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;

/** Coordinates durable configuration changes; core compatibility/rate behavior stays in domain objects. */
public final class CatalogService {
    private final CatalogRepository catalog;
    private final UserRepository users;
    private final AccountService accounts;
    private final TransactionTemplate transactions;
    private final StorageUnitFactory factory;
    private final Clock clock;
    public CatalogService(CatalogRepository catalog,UserRepository users,AccountService accounts,
                          TransactionTemplate transactions,StorageUnitFactory factory,Clock clock) {
        this.catalog=catalog; this.users=users; this.accounts=accounts;
        this.transactions=transactions; this.factory=factory; this.clock=clock;
    }
    private User actor(String id) { return accounts.requireActive(id).getUser(); }
    private void administrator(String id) {
        if (!actor(id).canPerform(Operation.MANAGE_FACILITIES)) { forbidden("Administrator access required"); }
    }
    private void rateManager(String actorId,String unitId) {
        User manager=actor(actorId); Unit unit=catalog.unit(Checks.id(unitId));
        if (manager.getRole()!=Role.WAREHOUSE_MANAGER || !manager.canPerform(Operation.MANAGE_BILLING)
                || unit.getWarehouseId()==null || !catalog.assigned(unit.getWarehouseId(),actorId)) {
            forbidden("An active assigned warehouse manager is required");
        }
        requireOperational(unit);
    }
    private void requireOperational(Unit unit) {
        if (!unit.isActive() || unit.getWarehouseId()!=null && !catalog.warehouse(unit.getWarehouseId()).isActive()) {
            conflict("Storage unit or warehouse is inactive");
        }
    }
    private void visible(String actorId,boolean active) {
        if (!active && actor(actorId).getRole()!=Role.SYSTEM_ADMIN) {
            throw new AccountException(AccountException.Kind.NOT_FOUND,"Catalog resource not found");
        }
    }
    private void forbidden(String message) { throw new AccountException(AccountException.Kind.FORBIDDEN,message); }
    private void conflict(String message) { throw new AccountException(AccountException.Kind.CONFLICT,message); }
    private String description(String value) {
        if (value==null) { return ""; }
        if (value.length()>1000) { throw new IllegalArgumentException("Description exceeds 1000 characters"); }
        return value.strip();
    }
    private String identity(String id) { return id==null ? UUID.randomUUID().toString() : Checks.id(id); }
    private String fingerprint(String... fields) {
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for (String field:fields) {
                byte[] bytes=String.valueOf(field).getBytes(StandardCharsets.UTF_8);
                digest.update((byte)(field==null ? 0 : 1));
                digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException("SHA256 unavailable",error); }
    }
    private String mutation(String actorId,String operation,String key,String hash,Runnable authorize,Supplier<String> change) {
        if (key==null || !key.matches("[A-Za-z0-9_-]{8,128}")) {
            throw new AccountException(AccountException.Kind.PRECONDITION,"A bounded Idempotency-Key is required");
        }
        return transactions.execute(status -> {
            authorize.run(); // Recheck current role/assignment inside the IMMEDIATE write transaction.
            Optional<MutationReceipt> receipt=users.findReceipt(actorId,operation,key);
            if (receipt.isPresent()) {
                if (!receipt.get().getRequestHash().equals(hash)) { conflict("Idempotency key was used for different input"); }
                return receipt.get().getResultId();
            }
            String result=change.get();
            catalog.audit(actorId,operation,"CATALOG",result,clock.instant());
            catalog.saveReceipt(actorId,operation,key,hash,result,clock.instant());
            return result;
        });
    }

    public Category category(String actorId,String id) {
        actor(actorId); Category item=catalog.category(Checks.id(id)); visible(actorId,item.isActive()); return item;
    }
    public ProductItem product(String actorId,String id) {
        actor(actorId); ProductItem item=catalog.product(Checks.id(id));
        visible(actorId,item.isActive() && catalog.category(item.getDomain().getCategory().getId()).isActive()); return item;
    }
    public Facility warehouse(String actorId,String id) {
        actor(actorId); Facility item=catalog.warehouse(Checks.id(id)); visible(actorId,item.isActive()); return item;
    }
    public Unit unit(String actorId,String id) {
        actor(actorId); Unit item=catalog.unit(Checks.id(id));
        visible(actorId,item.isActive() && (item.getWarehouseId()==null || catalog.warehouse(item.getWarehouseId()).isActive())); return item;
    }
    public CatalogFilter filter(String actorId,String q,String categoryId,String warehouseId,StorageType type,
                                Boolean active,int page,int size,String sort) {
        User user=actor(actorId);
        if (user.getRole()!=Role.SYSTEM_ADMIN) { active=true; }
        return new CatalogFilter(q,categoryId,warehouseId,type,active,page,size,sort);
    }
    public CatalogPage<Category> categories(String actorId,CatalogFilter requested) {
        CatalogFilter safe=filter(actorId,requested.getQuery(),requested.getCategoryId(),requested.getWarehouseId(),requested.getType(),
                requested.getActive(),requested.getPage(),requested.getSize(),requested.getSort());
        return transactions.execute(status -> catalog.categories(safe));
    }
    public CatalogPage<ProductItem> products(String actorId,CatalogFilter requested) {
        CatalogFilter safe=filter(actorId,requested.getQuery(),requested.getCategoryId(),requested.getWarehouseId(),requested.getType(),
                requested.getActive(),requested.getPage(),requested.getSize(),requested.getSort());
        return transactions.execute(status -> catalog.products(safe));
    }
    public CatalogPage<Facility> warehouses(String actorId,CatalogFilter requested) {
        CatalogFilter safe=filter(actorId,requested.getQuery(),requested.getCategoryId(),requested.getWarehouseId(),requested.getType(),
                requested.getActive(),requested.getPage(),requested.getSize(),requested.getSort());
        return transactions.execute(status -> catalog.warehouses(safe));
    }
    public CatalogPage<Unit> units(String actorId,CatalogFilter requested) {
        CatalogFilter safe=filter(actorId,requested.getQuery(),requested.getCategoryId(),requested.getWarehouseId(),requested.getType(),
                requested.getActive(),requested.getPage(),requested.getSize(),requested.getSort());
        return transactions.execute(status -> catalog.units(safe));
    }

    public Category saveCategory(String actorId,String id,String name,String details,boolean active,String key) {
        String hash=fingerprint(id,name,details,String.valueOf(active));
        String result=mutation(actorId,"P05_CATEGORY",key,hash,()->administrator(actorId),()-> {
            String target=identity(id);
            if (id!=null) { catalog.category(target); }
            catalog.saveCategory(new Category(new ProductCategory(target,name),description(details),active),id==null);
            return target;
        });
        return category(actorId,result);
    }
    public ProductItem saveProduct(String actorId,String id,String name,String categoryId,String details,String measurementUnit,
                                   int shelfLifeDays,BigDecimal min,BigDecimal max,boolean airflow,Set<StorageType> allowed,
                                   boolean active,String key) {
        if (!"KG".equals(measurementUnit) || allowed==null) { throw new IllegalArgumentException("Only KG and configured storage modes are supported"); }
        for (StorageType type:allowed) { if (type==null) { throw new IllegalArgumentException("Storage modes cannot be null"); } }
        String hash=fingerprint(id,name,categoryId,details,measurementUnit,String.valueOf(shelfLifeDays),String.valueOf(min),
                String.valueOf(max),String.valueOf(airflow),new TreeSet<>(allowed).toString(),String.valueOf(active));
        String result=mutation(actorId,"P05_PRODUCT",key,hash,()->administrator(actorId),()->{
            String target=identity(id); Category category=catalog.category(Checks.id(categoryId));
            if (active && !category.isActive()) { conflict("Active product requires an active category"); }
            if (id!=null) {
                catalog.product(target);
                if (catalog.productHasHistory(target)) { conflict("Referenced product definitions are retained; use status management"); }
            }
            Product model=new Product(target,name,category.getDomain(),new StorageConditions(min,max,airflow),allowed,shelfLifeDays);
            catalog.saveProduct(new ProductItem(model,description(details),active),id==null);
            return target;
        });
        return product(actorId,result);
    }
    public Facility saveWarehouse(String actorId,String id,String operatorId,String name,String location,String details,boolean active,String key) {
        String hash=fingerprint(id,operatorId,name,location,details,String.valueOf(active));
        String result=mutation(actorId,"P05_WAREHOUSE",key,hash,()->administrator(actorId),()->{
            String target=identity(id); User operator=actor(Checks.id(operatorId));
            if (operator.getRole()==Role.FARMER || operator.getRole()==Role.TRADER) { conflict("Product owners cannot be warehouse operators"); }
            if (id!=null) {
                Facility previous=catalog.warehouse(target);
                if (!previous.getDomain().getOperatorId().equals(operatorId)) { conflict("Warehouse operator identity is immutable"); }
                if (!active && occupiedWarehouse(previous).signum()>0) { conflict("Occupied warehouse cannot be deactivated"); }
            }
            Warehouse model=new Warehouse(target,operatorId,name,location);
            catalog.saveWarehouse(new Facility(model,description(details),active),id==null);
            if (id==null && (operator.getRole()==Role.WAREHOUSE_MANAGER || operator.getRole()==Role.WAREHOUSE_STAFF)) {
                model.assignStaff(operator); catalog.assignUser(target,operatorId,true);
            }
            return target;
        });
        return warehouse(actorId,result);
    }
    public Unit saveUnit(String actorId,String id,String code,StorageType type,BigDecimal capacity,String warehouseId,
                         BigDecimal min,BigDecimal max,boolean airflow,boolean active,String key) {
        String hash=fingerprint(id,code,String.valueOf(type),String.valueOf(capacity),warehouseId,
                String.valueOf(min),String.valueOf(max),String.valueOf(airflow),String.valueOf(active));
        String result=mutation(actorId,"P05_UNIT",key,hash,()->{ if(actor(actorId).getRole()!=Role.WAREHOUSE_MANAGER || !catalog.ownedBy(warehouseId,actorId)) administrator(actorId); },()->{
            if(actor(actorId).getRole()==Role.WAREHOUSE_MANAGER && !active) conflict("Owner unit configuration must remain active; an administrator handles deactivation");
            String target=identity(id);
            BigDecimal occupied=new BigDecimal("0.000");
            if (warehouseId!=null) {
                Checks.id(warehouseId);
                if (active && !catalog.warehouse(warehouseId).isActive()) { conflict("Active unit requires an active warehouse"); }
            }
            if (id!=null) {
                Unit old=catalog.unit(target); occupied=old.getOccupiedKg();
                if (old.getDomain().getStorageType()!=type || !Objects.equals(old.getWarehouseId(),warehouseId)) { conflict("Type is immutable; use assignment endpoint for moves"); }
                if (catalog.unitHasHistory(target)) {
                    StorageConditions oldConditions=old.getDomain().getConditions();
                    if (oldConditions.getMinimumCelsius().compareTo(min)!=0 || oldConditions.getMaximumCelsius().compareTo(max)!=0
                            || oldConditions.hasAirflow()!=airflow) { conflict("Referenced environmental configuration is immutable"); }
                }
            }
            StorageUnit model=factory.create(target,Objects.requireNonNull(type),capacity,new StorageConditions(min,max,airflow));
            if (capacity.compareTo(occupied)<0 || !active && occupied.signum()>0) { conflict("Capacity/status would conflict with occupied stock"); }
            if (id==null && warehouseId!=null) { catalog.warehouse(warehouseId).getDomain().attachUnit(model); }
            catalog.saveUnit(new Unit(model,Checks.text(code,"Unit code"),warehouseId,active,occupied),id==null);
            return target;
        });
        return unit(actorId,result);
    }
    public Unit assignUnit(String actorId,String unitId,String warehouseId,String key) {
        String result=mutation(actorId,"P05_UNIT_ASSIGN",key,fingerprint(unitId,warehouseId),()->administrator(actorId),()->{
            Unit unit=catalog.unit(Checks.id(unitId));
            if (!Objects.equals(unit.getWarehouseId(),warehouseId)) {
                if (catalog.unitHasHistory(unitId) || unit.getOccupiedKg().signum()>0) { conflict("A unit with stock history cannot be moved or detached"); }
                StorageUnit model=unit.getDomain();
                if (unit.getWarehouseId()!=null) { model=catalog.warehouse(unit.getWarehouseId()).getDomain().detachEmptyUnit(unitId); }
                if (warehouseId!=null) {
                    Facility destination=catalog.warehouse(Checks.id(warehouseId));
                    if (!destination.isActive()) { conflict("Destination warehouse is inactive"); }
                    destination.getDomain().attachUnit(model);
                }
                catalog.assignUnit(unitId,warehouseId);
            }
            return unitId;
        });
        return unit(actorId,result);
    }
    public void assignUser(String actorId,String warehouseId,String userId,boolean assign,String key) {
        mutation(actorId,"P05_STAFF_ASSIGN",key,fingerprint(warehouseId,userId,String.valueOf(assign)),()->administrator(actorId),()->{
            Facility facility=catalog.warehouse(Checks.id(warehouseId));
            User staff=users.findById(Checks.id(userId)).orElseThrow(()->new AccountException(AccountException.Kind.NOT_FOUND,"Account not found")).getUser();
            if (assign) {
                if (!facility.isActive()) { conflict("Cannot assign an inactive warehouse"); }
                facility.getDomain().assignStaff(staff); // Reuse actual capability validation.
            } else if (staff.getRole()!=Role.WAREHOUSE_MANAGER && staff.getRole()!=Role.WAREHOUSE_STAFF) {
                forbidden("Only operational users can be assigned");
            }
            catalog.assignUser(warehouseId,userId,assign);
            return warehouseId;
        });
    }
    public void status(String actorId,String resource,String id,boolean active,String key) {
        mutation(actorId,"P05_STATUS_"+resource,key,fingerprint(id,String.valueOf(active)),()->administrator(actorId),()->{
            Checks.id(id);
            switch(resource) {
                case "category" -> { Category old=catalog.category(id); catalog.saveCategory(new Category(old.getDomain(),old.getDescription(),active),false); }
                case "product" -> {
                    ProductItem old=catalog.product(id);
                    if (active && !catalog.category(old.getDomain().getCategory().getId()).isActive()) { conflict("Category is inactive"); }
                    catalog.saveProduct(new ProductItem(old.getDomain(),old.getDescription(),active),false);
                }
                case "warehouse" -> {
                    Facility old=catalog.warehouse(id);
                    if (!active && occupiedWarehouse(old).signum()>0) { conflict("Warehouse is occupied"); }
                    catalog.saveWarehouse(new Facility(old.getDomain(),old.getDescription(),active),false);
                }
                case "unit" -> {
                    Unit old=catalog.unit(id);
                    if (!active && old.getOccupiedKg().signum()>0) { conflict("Unit is occupied"); }
                    if (active && old.getWarehouseId()!=null && !catalog.warehouse(old.getWarehouseId()).isActive()) { conflict("Warehouse is inactive"); }
                    catalog.saveUnit(new Unit(old.getDomain(),old.getCode(),old.getWarehouseId(),active,old.getOccupiedKg()),false);
                }
                default -> throw new IllegalArgumentException("Unsupported status resource");
            }
            return id;
        });
    }
    public BigDecimal allocatableWarehouse(Facility facility) {
        BigDecimal result=new BigDecimal("0.000");
        if (!facility.isActive()) { return result; }
        for (StorageUnit model:facility.getDomain().getUnits()) {
            Unit unit=catalog.unit(model.getId());
            if (unit.isActive()) { result=result.add(model.getCapacityKg().subtract(unit.getOccupiedKg())); }
        }
        return result;
    }
    public BigDecimal occupiedWarehouse(Facility facility) {
        BigDecimal result=new BigDecimal("0.000");
        for (StorageUnit unit:facility.getDomain().getUnits()) { result=result.add(catalog.unit(unit.getId()).getOccupiedKg()); }
        return result;
    }
    public List<StorageRate> rates(String actorId,String unitId) { unit(actorId,unitId); return catalog.rates(unitId); }
    public StorageRate currentRate(String actorId,String unitId,Instant at) {
        Checks.instant(at);
        for (StorageRate rate:rates(actorId,unitId)) { if (!rate.getEffectiveFrom().isAfter(at)) { return rate; } }
        throw new AccountException(AccountException.Kind.NOT_FOUND,"No applicable rate at requested instant");
    }
    public StorageRate addRate(String actorId,String unitId,Instant from,BillingPeriod period,BigDecimal base,BigDecimal energy,BigDecimal ventilation,String key) {
        String result=mutation(actorId,"P05_RATE",key,fingerprint(unitId,String.valueOf(from),String.valueOf(period),
                String.valueOf(base),String.valueOf(energy),String.valueOf(ventilation)),()->rateManager(actorId,unitId),()->{
            if (Checks.instant(from).isBefore(clock.instant())) { conflict("New rates cannot be backdated"); }
            StorageRate rate=new StorageRate(UUID.randomUUID().toString(),unitId,from,period,base,energy,ventilation);
            StorageUnit model=catalog.unit(unitId).getDomain();
            for (StorageRate existing:catalog.rates(unitId)) {
                if (existing.getEffectiveFrom().equals(from)) { conflict("A rate already starts at this instant"); }
                model.registerRate(existing);
            }
            model.registerRate(rate);
            catalog.addRate(rate); return rate.getId();
        });
        for (StorageRate rate:catalog.rates(unitId)) { if (rate.getId().equals(result)) { return rate; } }
        throw new IllegalStateException("Committed rate not found");
    }
    public boolean compatible(String actorId,String productId,String unitId) {
        ProductItem product=product(actorId,productId); Unit unit=unit(actorId,unitId);
        // A base-class reference dispatches to General/Cold/Refrigerated/Ventilated behavior.
        return unit.getDomain().isCompatible(product.getDomain());
    }
}
