package bd.edu.diu.stockpilot.api.dto;

import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogData.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.storage.*;
import java.math.BigDecimal;
import java.util.*;

/** Safe response DTO projection: decimal values are strings, internal domain graphs never serialize. */
public final class CatalogResponses {
    private CatalogResponses() { }
    public static final class Resource {
        private final Map<String,Object> fields;
        public Resource(Map<String,Object> fields) { this.fields=Collections.unmodifiableMap(new LinkedHashMap<>(fields)); }
        @com.fasterxml.jackson.annotation.JsonAnyGetter
        public Map<String,Object> getFields() { return fields; }
    }
    public static final class Page {
        private final List<Resource> items;
        private final int page;
        private final int size;
        private final long total;
        public Page(CatalogPage<?> source,List<Resource> items) { this.items=List.copyOf(items); page=source.getPage(); size=source.getSize(); total=source.getTotal(); }
        public List<Resource> getItems() { return items; }
        public int getPage() { return page; }
        public int getSize() { return size; }
        public long getTotal() { return total; }
    }
    private static Map<String,Object> base(String id,String name,String description,boolean active) {
        Map<String,Object> fields=new LinkedHashMap<>();
        fields.put("id",id); fields.put("name",name); fields.put("description",description); fields.put("active",active);
        return fields;
    }
    public static Resource category(Category item) {
        return new Resource(base(item.getDomain().getId(),item.getDomain().getName(),item.getDescription(),item.isActive()));
    }
    public static Resource product(ProductItem item) {
        bd.edu.diu.stockpilot.domain.product.Product p=item.getDomain();
        Map<String,Object> fields=base(p.getId(),p.getName(),item.getDescription(),item.isActive());
        fields.put("categoryId",p.getCategory().getId()); fields.put("measurementUnit","KG"); fields.put("shelfLifeDays",p.getShelfLifeDays());
        conditions(fields,p.getRequirements(),"requiresAirflow");
        List<StorageType> types=new ArrayList<>();
        for (StorageType type:StorageType.values()) { if (p.allows(type)) { types.add(type); } }
        fields.put("allowedStorageTypes",types);
        return new Resource(fields);
    }
    public static Resource warehouse(Facility item,BigDecimal occupied,BigDecimal allocatable) {
        Warehouse w=item.getDomain();
        Map<String,Object> fields=base(w.getId(),w.getName(),item.getDescription(),item.isActive());
        fields.put("operatorId",w.getOperatorId()); fields.put("location",w.getLocation());
        BigDecimal configured=new BigDecimal("0.000");
        for (StorageUnit unit:w.getUnits()) { configured=configured.add(unit.getCapacityKg()); }
        capacity(fields,configured,occupied); fields.put("allocatableCapacityKg",allocatable.toPlainString()); fields.put("unitCount",w.getUnits().size());
        return new Resource(fields);
    }
    public static Resource unit(Unit item) {
        StorageUnit u=item.getDomain(); Map<String,Object> fields=new LinkedHashMap<>();
        fields.put("id",u.getId()); fields.put("code",item.getCode()); fields.put("warehouseId",item.getWarehouseId());
        fields.put("storageType",u.getStorageType()); fields.put("active",item.isActive());
        conditions(fields,u.getConditions(),"hasAirflow"); capacity(fields,u.getCapacityKg(),item.getOccupiedKg());
        return new Resource(fields);
    }
    public static Resource rate(StorageRate r,StorageUnit unit) {
        Map<String,Object> fields=new LinkedHashMap<>();
        fields.put("id",r.getId()); fields.put("storageUnitId",r.getUnitId()); fields.put("effectiveFrom",r.getEffectiveFrom());
        fields.put("period",r.getPeriod()); fields.put("currency","BDT");
        fields.put("baseRate",r.getBaseRate().toPlainString()); fields.put("energyRate",r.getEnergyRate().toPlainString());
        fields.put("ventilationRate",r.getVentilationRate().toPlainString());
        fields.put("effectiveRate",unit.effectiveRate(r).toPlainString());
        return new Resource(fields);
    }
    public static Resource compatibility(boolean compatible,ProductItem product,Unit unit,boolean warehouseActive) {
        Map<String,Object> fields=new LinkedHashMap<>();
        boolean operational=product.isActive() && unit.isActive() && warehouseActive;
        fields.put("compatible",compatible);
        fields.put("operational",operational);
        fields.put("explanation",compatible ? "Configured storage mode, airflow and temperature envelope satisfy product requirements" :
                "Configured storage mode, airflow or temperature envelope does not satisfy product requirements");
        fields.put("availableCapacityKg",unit.getDomain().getCapacityKg().subtract(unit.getOccupiedKg()).toPlainString());
        fields.put("allocationPerformed",false); fields.put("capacityAssessedForQuantity",false);
        return new Resource(fields);
    }
    private static void conditions(Map<String,Object> f,StorageConditions c,String airflowKey) {
        f.put("minimumCelsius",c.getMinimumCelsius().toPlainString()); f.put("maximumCelsius",c.getMaximumCelsius().toPlainString());
        f.put(airflowKey,c.hasAirflow());
    }
    private static void capacity(Map<String,Object> f,BigDecimal total,BigDecimal occupied) {
        f.put("capacityKg",total.toPlainString()); f.put("occupiedCapacityKg",occupied.toPlainString());
        f.put("availableCapacityKg",total.subtract(occupied).toPlainString());
    }
}
