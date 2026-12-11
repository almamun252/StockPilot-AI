package bd.edu.diu.stockpilot.infrastructure.persistence;

import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.application.inventory.InventoryData.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogPage;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.repository.InventoryRepository;
import org.springframework.jdbc.core.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;

public final class JdbcInventoryRepository implements InventoryRepository {
    private final JdbcTemplate jdbc;
    private static final String BATCH_SELECT="SELECT b.*,d.request_id,d.inspection_id,d.received_by,d.deposited_at,d.accepted_grams,d.initial_cost_paisa FROM storage_batches b JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id";
    public JdbcInventoryRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private Instant instant(String value) { return value==null ? null : Instant.parse(value); }
    private <T> T required(List<T> rows) {
        if (rows.isEmpty()) { throw new AccountException(AccountException.Kind.NOT_FOUND,"Inventory resource not found"); }
        return rows.get(0);
    }
    private Request mapRequest(ResultSet r,int index) throws SQLException {
        String date=r.getString("harvest_on"); String type=r.getString("preferred_storage_type");
        long estimateValue=r.getLong("estimated_cost_paisa");
        Long estimate=r.wasNull() ? null : estimateValue;
        int daysValue=r.getInt("intended_storage_days");
        Integer days=r.wasNull() ? null : daysValue;
        return new Request(r.getString("id"),r.getString("owner_id"),r.getString("product_id"),r.getString("warehouse_id"),
                BigDecimal.valueOf(r.getLong("requested_grams"),3),instant(r.getString("submitted_at")),date==null ? null : LocalDate.parse(date),
                r.getBoolean("own_produce"),r.getString("supplier_lot_reference"),RequestStatus.valueOf(r.getString("status")),
                r.getString("decided_by"),instant(r.getString("decided_at")),r.getString("approval_inspection_id"),r.getString("decision_reason"),
                type==null ? null : StorageType.valueOf(type),estimate==null ? null : BigDecimal.valueOf(estimate,2),days,r.getString("notes"));
    }
    @Override public void complete(String actor,String operation,String key,String hash,String result,Instant at) {
        jdbc.update("INSERT INTO audit_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),actor,operation,"INVENTORY",result,at.toString(),UUID.randomUUID().toString(),"Authorized intake operation completed");
        jdbc.update("INSERT INTO idempotency_requests VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),actor,operation,key,hash,"INVENTORY",result,at.toString());
    }
    @Override public Request request(String id) { return required(jdbc.query("SELECT * FROM storage_requests WHERE id=?",this::mapRequest,id)); }
    private Inspection mapInspection(ResultSet r,int index) throws SQLException {
        return new Inspection(r.getString("id"),r.getString("request_id"),r.getString("inspector_id"),Role.valueOf(r.getString("inspector_role")),
                instant(r.getString("inspected_at")),ProductCondition.valueOf(r.getString("condition")),r.getBoolean("accepted"),
                BigDecimal.valueOf(r.getLong("temperature_centi_c"),2),BigDecimal.valueOf(r.getLong("received_grams"),3),r.getString("notes"),r.getString("stage"));
    }
    @Override public Inspection inspection(String id) { return required(jdbc.query("SELECT * FROM intake_inspections WHERE id=?",this::mapInspection,id)); }
    @Override public Optional<Inspection> latestInspection(String request) {
        return jdbc.query("SELECT * FROM intake_inspections WHERE request_id=? ORDER BY sequence_number DESC LIMIT 1",this::mapInspection,request).stream().findFirst();
    }
    private Batch mapBatch(ResultSet r,int index) throws SQLException {
        return new Batch(r.getString("id"),r.getString("deposit_id"),r.getString("request_id"),r.getString("storage_unit_id"),r.getString("rate_id"),
                r.getString("inspection_id"),r.getString("received_by"),instant(r.getString("deposited_at")),
                BigDecimal.valueOf(r.getLong("accepted_grams"),3),BigDecimal.valueOf(r.getLong("remaining_grams"),3),
                BigDecimal.valueOf(r.getLong("initial_cost_paisa"),2),instant(r.getString("billed_until")),LocalDate.parse(r.getString("expires_on")),r.getLong("version"));
    }
    @Override public Batch batch(String id) { return required(jdbc.query(BATCH_SELECT+" WHERE b.id=?",this::mapBatch,id)); }
    @Override public Batch deposit(String id) { return required(jdbc.query(BATCH_SELECT+" WHERE d.id=?",this::mapBatch,id)); }
    private long grams(BigDecimal value) { return value.movePointRight(3).longValueExact(); }
    @Override public void insertRequest(Request r) {
        jdbc.update("INSERT INTO storage_requests(id,owner_id,warehouse_id,product_id,requested_grams,harvest_on,own_produce,supplier_lot_reference,status,submitted_at,notes,preferred_storage_type,estimated_cost_paisa,intended_storage_days) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                r.getId(),r.getOwnerId(),r.getWarehouseId(),r.getProductId(),grams(r.getQuantityKg()),r.getHarvestOn()==null ? null : r.getHarvestOn().toString(),
                r.isOwnProduce(),r.getSupplierLotReference(),r.getStatus().name(),r.getSubmittedAt().toString(),r.getNotes(),
                r.getPreferredStorageType()==null ? null : r.getPreferredStorageType().name(),
                r.getEstimatedInitialCostBdt()==null ? null : r.getEstimatedInitialCostBdt().movePointRight(2).longValueExact(),r.getIntendedStorageDays());
        event(r.getId(),null,RequestStatus.SUBMITTED,r.getOwnerId(),"Customer submission",r.getSubmittedAt());
    }
    @Override public void insertInspection(Inspection i) {
        jdbc.update("INSERT INTO intake_inspections(id,request_id,inspector_id,inspected_at,accepted,temperature_centi_c,condition,notes,received_grams,inspector_role,stage,sequence_number) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                i.getId(),i.getRequestId(),i.getInspectorId(),i.getInspectedAt().toString(),i.isAccepted(),i.getTemperatureCelsius().movePointRight(2).longValueExact(),
                i.getCondition().name(),i.getNotes(),grams(i.getReceivedKg()),i.getInspectorRole().name(),i.getStage(),nextInspection(i.getRequestId()));
    }
    private long nextInspection(String id) {
        return jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number),0)+1 FROM intake_inspections WHERE request_id=?",Long.class,id);
    }
    @Override public void transition(Request r,RequestStatus state,String actor,String reason,String inspection,Instant at) {
        int changed=jdbc.update("UPDATE storage_requests SET status=?,decided_by=?,decided_at=?,decision_reason=?,approval_inspection_id=COALESCE(?,approval_inspection_id) WHERE id=? AND status=?",
                state.name(),actor,at.toString(),reason,inspection,r.getId(),r.getStatus().name());
        if (changed!=1) { throw new AccountException(AccountException.Kind.CONFLICT,"Request state changed"); }
        event(r.getId(),r.getStatus(),state,actor,reason,at);
    }
    private void event(String id,RequestStatus from,RequestStatus to,String actor,String reason,Instant at) {
        jdbc.update("INSERT INTO storage_request_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),id,from==null ? null : from.name(),to.name(),actor,at.toString(),reason,
                jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number),0)+1 FROM storage_request_events WHERE request_id=?",Long.class,id));
    }
    @Override public void insertBatch(StorageBatch b,String inspection) {
        StockDeposit d=b.getDeposit();
        jdbc.update("INSERT INTO stock_deposits(id,request_id,accepted_grams,initial_cost_paisa,received_by,deposited_at,inspection_id) VALUES (?,?,?,?,?,?,?)",
                d.getId(),d.getRequest().getId(),grams(d.getAcceptedKg()),d.getInitialCost().movePointRight(2).longValueExact(),d.getReceivedBy(),d.getDepositedAt().toString(),inspection);
        jdbc.update("INSERT INTO storage_batches(id,deposit_id,storage_unit_id,rate_id,expires_on,remaining_grams,billed_until,version) VALUES (?,?,?,?,?,?,?,?)",
                b.getId(),d.getId(),b.getUnit().getId(),b.getRate().getId(),b.getExpiresOn().toString(),grams(b.getRemainingKg()),b.getBilledUntil().toString(),b.getVersion());
        StockMovement m=b.getMovements().get(0);
        jdbc.update("INSERT INTO stock_movements(id,batch_id,kind,deposit_id,quantity_grams,occurred_at) VALUES (?,?,?,?,?,?)",
                UUID.randomUUID().toString(),b.getId(),m.getKind().name(),d.getId(),grams(m.getQuantityKg()),m.getOccurredAt().toString());
    }
    private String scope(String actor,boolean customer,InventoryFilter f,List<Object> args,String timeColumn,String unitColumn) {
        StringBuilder where=new StringBuilder(" WHERE ");
        if (customer) { where.append("r.owner_id=?"); args.add(actor); }
        else { where.append("EXISTS(SELECT 1 FROM warehouse_assignments wa WHERE wa.warehouse_id=r.warehouse_id AND wa.user_id=?)"); args.add(actor); }
        for (String[] filter:new String[][]{{"r.owner_id",f.getOwnerId()},{"r.warehouse_id",f.getWarehouseId()},{"r.product_id",f.getProductId()}}) {
            if (filter[1]!=null) { where.append(" AND "+filter[0]+"=?"); args.add(filter[1]); }
        }
        if (unitColumn!=null && f.getUnitId()!=null) { where.append(" AND "+unitColumn+"=?"); args.add(f.getUnitId()); }
        if (f.getFrom()!=null) { where.append(" AND "+timeColumn+">=?"); args.add(f.getFrom().toString()); }
        if (f.getTo()!=null) { where.append(" AND "+timeColumn+"<=?"); args.add(f.getTo().toString()); }
        return where.toString();
    }
    private <T> CatalogPage<T> page(String select,String from,String where,List<Object> args,InventoryFilter filter,String order,RowMapper<T> mapper) {
        Long count=jdbc.queryForObject("SELECT COUNT(*) "+from+where,Long.class,args.toArray());
        args.add(filter.getSize()); args.add(Math.multiplyExact(filter.getPage(),filter.getSize()));
        return new CatalogPage<>(jdbc.query(select+" "+from+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",mapper,args.toArray()),filter.getPage(),filter.getSize(),Objects.requireNonNull(count));
    }
    @Override public CatalogPage<Request> requests(String actor,boolean customer,InventoryFilter f) {
        List<Object> args=new ArrayList<>(); String where=scope(actor,customer,f,args,"r.submitted_at",null);
        if (f.getStatus()!=null) { RequestStatus.valueOf(f.getStatus()); where+=" AND r.status=?"; args.add(f.getStatus()); }
        if (!f.getQuery().isEmpty()) { where+=" AND instr(r.id,?)>0"; args.add(f.getQuery()); }
        return page("SELECT r.*","FROM storage_requests r",where,args,f,"r.submitted_at DESC,r.id",this::mapRequest);
    }
    private String batchWhere(String actor,boolean customer,InventoryFilter f,List<Object> args) {
        String where=scope(actor,customer,f,args,"d.deposited_at","b.storage_unit_id");
        if (f.getStatus()!=null) {
            if (!Set.of("ACTIVE","EMPTY").contains(f.getStatus())) { throw new IllegalArgumentException("Batch status must be ACTIVE or EMPTY"); }
            where+=f.getStatus().equals("ACTIVE") ? " AND b.remaining_grams>0" : " AND b.remaining_grams=0";
        }
        if (!f.getQuery().isEmpty()) { where+=" AND instr(b.id,?)>0"; args.add(f.getQuery()); }
        return where;
    }
    @Override public CatalogPage<Batch> batches(String actor,boolean customer,InventoryFilter f) {
        List<Object> args=new ArrayList<>(); String where=batchWhere(actor,customer,f,args);
        return page("SELECT b.*,d.request_id,d.inspection_id,d.received_by,d.deposited_at,d.accepted_grams,d.initial_cost_paisa",
                "FROM storage_batches b JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id",where,args,f,"d.deposited_at DESC,b.id",this::mapBatch);
    }
    private Map<String,Object> inspectionView(ResultSet r,int index) throws SQLException {
        Inspection i=mapInspection(r,index); Map<String,Object> out=new LinkedHashMap<>();
        out.put("id",i.getId()); out.put("requestId",i.getRequestId()); out.put("inspectorId",i.getInspectorId()); out.put("inspectedAt",i.getInspectedAt().toString());
        out.put("accepted",i.isAccepted()); out.put("condition",i.getCondition().name()); out.put("temperatureCelsius",i.getTemperatureCelsius().toPlainString());
        out.put("receivedKg",i.getReceivedKg().toPlainString()); out.put("notes",i.getNotes()); out.put("stage",i.getStage()); return out;
    }
    @Override public List<Map<String,Object>> inspections(String request) { return jdbc.query("SELECT * FROM intake_inspections WHERE request_id=? ORDER BY sequence_number",this::inspectionView,request); }
    @Override public List<Map<String,Object>> events(String request) {
        return jdbc.query("SELECT * FROM storage_request_events WHERE request_id=? ORDER BY sequence_number",
                (r,n)->{ Map<String,Object> m=new LinkedHashMap<>(); m.put("id",r.getString("id")); m.put("fromStatus",r.getString("from_status")); m.put("toStatus",r.getString("to_status"));
                    m.put("actorId",r.getString("actor_id")); m.put("occurredAt",r.getString("occurred_at")); m.put("reason",r.getString("reason")); return m; },request);
    }
    private Map<String,Object> mapMovement(ResultSet r,int index) throws SQLException {
        Map<String,Object> out=new LinkedHashMap<>();
        for (String name:List.of("id","batchId","depositId","productId","ownerId","warehouseId","unitId","operatorId","occurredAt","kind")) {
            out.put(name,r.getString(name));
        }
        out.put("quantityKg",BigDecimal.valueOf(r.getLong("quantity_grams"),3).toPlainString()); return out;
    }
    private static final String MOVEMENT_FROM="FROM stock_movements m JOIN storage_batches b ON b.id=m.batch_id JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id";
    private static final String MOVEMENT_SELECT="SELECT m.id,m.batch_id AS batchId,m.deposit_id AS depositId,r.product_id AS productId,r.owner_id AS ownerId,r.warehouse_id AS warehouseId,b.storage_unit_id AS unitId,d.received_by AS operatorId,m.occurred_at AS occurredAt,m.kind,m.quantity_grams";
    private String movementFrom() { return MOVEMENT_FROM+(hasReleases() ? " LEFT JOIN stock_releases sr ON sr.id=m.release_id" : ""); }
    private boolean hasReleases() { return jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE name='stock_releases' AND type='table'",Integer.class)>0; }
    private String movementSelect() { return hasReleases() ? MOVEMENT_SELECT.replace("d.received_by AS operatorId","COALESCE(sr.released_by,d.received_by) AS operatorId") : MOVEMENT_SELECT; }
    @Override public CatalogPage<Map<String,Object>> movements(String actor,boolean customer,InventoryFilter f) {
        List<Object> args=new ArrayList<>(); String where=scope(actor,customer,f,args,"m.occurred_at","b.storage_unit_id");
        if (!f.getQuery().isEmpty()) { where+=" AND instr(m.batch_id,?)>0"; args.add(f.getQuery()); }
        return page(movementSelect(),movementFrom(),where,args,f,"m.occurred_at DESC,m.id",this::mapMovement);
    }
    @Override public Map<String,Object> movement(String id) { return required(jdbc.query(movementSelect()+" "+movementFrom()+" WHERE m.id=?",this::mapMovement,id)); }
    @Override public List<Map<String,Object>> summaries(String actor,boolean customer,InventoryFilter f,String group) {
        String column=switch(group) { case "product"->"r.product_id"; case "warehouse"->"r.warehouse_id"; case "unit"->"b.storage_unit_id"; case "customer"->"r.owner_id"; case "total"->"'ALL'"; default->throw new IllegalArgumentException("Invalid summary group"); };
        List<Object> args=new ArrayList<>(); String where=batchWhere(actor,customer,f,args);
        args.add(f.getSize()); args.add(Math.multiplyExact(f.getPage(),f.getSize()));
        return jdbc.query("SELECT "+column+" AS groupId,COUNT(*) AS batches,COALESCE(SUM(b.remaining_grams),0) AS grams FROM storage_batches b JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id"+
                where+(group.equals("total")?"":" GROUP BY "+column)+" ORDER BY groupId LIMIT ? OFFSET ?",
                (r,n)->Map.of("groupId",r.getString("groupId"),"batchCount",r.getLong("batches"),"quantityKg",BigDecimal.valueOf(r.getLong("grams"),3).toPlainString()),args.toArray());
    }
}
