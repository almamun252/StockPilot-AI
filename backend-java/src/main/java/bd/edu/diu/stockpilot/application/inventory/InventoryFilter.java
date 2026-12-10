package bd.edu.diu.stockpilot.application.inventory;
import bd.edu.diu.stockpilot.util.Checks;
import java.time.Instant;
public final class InventoryFilter {
    private final String ownerId,warehouseId,productId,unitId,status,query;
    private final Instant from,to;
    private final int page,size;
    public InventoryFilter(String ownerId,String warehouseId,String productId,String unitId,String status,String query,Instant from,Instant to,int page,int size) {
        this.ownerId=id(ownerId); this.warehouseId=id(warehouseId); this.productId=id(productId); this.unitId=id(unitId);
        if (from!=null) { Checks.instant(from); } if (to!=null) { Checks.instant(to); }
        this.status=status; this.query=query==null ? "" : query.strip(); this.from=from; this.to=to;
        if (page<0 || page>1000000 || size<1 || size>100 || this.query.length()>120 || from!=null && to!=null && from.isAfter(to)) {
            throw new IllegalArgumentException("Invalid inventory filters");
        }
        this.page=page; this.size=size;
    }
    private String id(String value) { return value==null ? null : Checks.id(value); }
    public String getOwnerId() { return ownerId; }
    public String getWarehouseId() { return warehouseId; }
    public String getProductId() { return productId; }
    public String getUnitId() { return unitId; }
    public String getStatus() { return status; }
    public String getQuery() { return query; }
    public Instant getFrom() { return from; }
    public Instant getTo() { return to; }
    public int getPage() { return page; }
    public int getSize() { return size; }
}
