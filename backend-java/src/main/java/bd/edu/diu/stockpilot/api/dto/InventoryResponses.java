package bd.edu.diu.stockpilot.api.dto;
import bd.edu.diu.stockpilot.application.inventory.InventoryData.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import java.util.*;
import java.math.BigDecimal;
public final class InventoryResponses {
    private InventoryResponses() { }
    public static CatalogResponses.Resource request(Request r) {
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("id",r.getId()); out.put("ownerId",r.getOwnerId()); out.put("productId",r.getProductId()); out.put("warehouseId",r.getWarehouseId());
        out.put("quantityKg",r.getQuantityKg().toPlainString()); out.put("submittedAt",r.getSubmittedAt()); out.put("status",r.getStatus());
        out.put("harvestOn",r.getHarvestOn()); out.put("ownProduce",r.isOwnProduce()); out.put("supplierLotReference",r.getSupplierLotReference());
        out.put("preferredStorageType",r.getPreferredStorageType()); out.put("estimatedInitialCostBdt",r.getEstimatedInitialCostBdt()==null ? null : r.getEstimatedInitialCostBdt().toPlainString());
        out.put("intendedStorageDays",r.getIntendedStorageDays()); out.put("notes",r.getNotes()); out.put("decisionReason",r.getReason());
        return new CatalogResponses.Resource(out);
    }
    public static CatalogResponses.Resource inspection(Inspection i) {
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("id",i.getId()); out.put("requestId",i.getRequestId()); out.put("inspectorId",i.getInspectorId()); out.put("inspectedAt",i.getInspectedAt());
        out.put("condition",i.getCondition()); out.put("accepted",i.isAccepted()); out.put("receivedKg",i.getReceivedKg().toPlainString());
        out.put("temperatureCelsius",i.getTemperatureCelsius().toPlainString()); out.put("notes",i.getNotes()); out.put("stage",i.getStage());
        return new CatalogResponses.Resource(out);
    }
    public static CatalogResponses.Resource batch(Batch b,Request r,Inspection receipt,StorageRate rate) {
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("id",b.getId()); out.put("depositId",b.getDepositId()); out.put("requestId",r.getId()); out.put("ownerId",r.getOwnerId());
        out.put("productId",r.getProductId()); out.put("warehouseId",r.getWarehouseId()); out.put("unitId",b.getUnitId());
        out.put("depositedAt",b.getDepositedAt()); out.put("receivedBy",b.getReceivedBy()); out.put("inspectionId",b.getInspectionId());
        out.put("conditionAtReceipt",receipt.getCondition()); out.put("originalQuantityKg",b.getOriginalKg().toPlainString());
        out.put("remainingQuantityKg",b.getRemainingKg().toPlainString()); out.put("initialCostBdt",b.getInitialCostBdt().toPlainString());
        out.put("billingActiveFrom",b.getDepositedAt()); out.put("billedUntil",b.getBilledUntil()); out.put("version",b.getVersion()); out.put("expiresOn",b.getExpiresOn());
        out.put("status",b.getRemainingKg().signum()>0 ? "ACTIVE" : "EMPTY");
        out.put("rateSnapshot",Map.of("id",rate.getId(),"period",rate.getPeriod(),"currency",rate.getCurrency(),"effectiveFrom",rate.getEffectiveFrom(),
                "baseRate",rate.getBaseRate().toPlainString(),"energyRate",rate.getEnergyRate().toPlainString(),"ventilationRate",rate.getVentilationRate().toPlainString()));
        return new CatalogResponses.Resource(out);
    }
}
