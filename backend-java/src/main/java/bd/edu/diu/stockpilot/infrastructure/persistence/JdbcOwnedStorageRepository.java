package bd.edu.diu.stockpilot.infrastructure.persistence;
import bd.edu.diu.stockpilot.repository.OwnedStorageRepository;
import bd.edu.diu.stockpilot.application.account.AccountException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
public final class JdbcOwnedStorageRepository implements OwnedStorageRepository {
    private final JdbcTemplate jdbc;
    public JdbcOwnedStorageRepository(JdbcTemplate jdbc) {
        this.jdbc=jdbc;
    }
    private Map<String,Object> required(List<Map<String,Object>> rows) {
        if (rows.isEmpty()) throw new AccountException(AccountException.Kind.NOT_FOUND,"Record unavailable");
        return rows.get(0);
    }
    private void insert(String table,Map<String,Object> values) {
        // Table and field names are server-built constants, never request keys.
        String columns=String.join(",",values.keySet());
        jdbc.update("INSERT INTO "+table+"("+columns+") VALUES ("+String.join(",",Collections.nCopies(values.size(),"?"))+")",values.values().toArray());
    }
    @Override public Map<String,Object> location(String id) {
        return required(jdbc.queryForList("SELECT * FROM personal_locations WHERE id=?",id));
    }
    @Override public List<Map<String,Object>> locations(String owner) {
        return jdbc.queryForList("SELECT * FROM personal_locations WHERE owner_id=? ORDER BY name LIMIT 100",owner);
    }
    @Override public void saveLocation(Map<String,Object> values,boolean create) {
        if(create) {
            insert("personal_locations",values);
            return;
        }
        List<Object> parameters=new ArrayList<>();
        List<String> columns=new ArrayList<>();
        for(var entry:values.entrySet()) if(!Set.of("id","owner_id").contains(entry.getKey())) {
            columns.add(entry.getKey()+"=?");
            parameters.add(entry.getValue());
        }
        parameters.add(values.get("id"));
        jdbc.update("UPDATE personal_locations SET "+String.join(",",columns)+",version=version+1 WHERE id=?",parameters.toArray());
    }
    @Override public Map<String,Object> stock(String id) {
        return required(jdbc.queryForList("SELECT s.*,p.name AS product_name,l.name AS location_name,u.code AS unit_name,u.warehouse_id FROM owned_inventory s JOIN products p ON p.id=s.product_id LEFT JOIN personal_locations l ON l.id=s.location_id LEFT JOIN storage_units u ON u.id=s.unit_id WHERE s.id=?",id));
    }
    @Override public Map<String,Object> stockFinancials(String id) {
        return jdbc.queryForMap("SELECT (SELECT COALESCE(SUM(revenue_paisa),0) FROM owned_sales WHERE stock_id=?) AS revenue_paisa,(SELECT COALESCE(SUM(profit_paisa),0) FROM owned_sales WHERE stock_id=?) AS profit_paisa,(SELECT COUNT(*) FROM owned_sales WHERE stock_id=? AND profit_paisa IS NULL) AS incomplete_sales,(SELECT COALESCE(SUM(amount_paisa),0) FROM owned_expenses WHERE stock_id=? AND paid=0) AS outstanding_paisa",id,id,id,id);
    }
    @Override public Map<String,Object> productSummary(String owner) {
        var result=jdbc.queryForMap("SELECT COALESCE(SUM(remaining_grams),0) AS remaining_grams,COALESCE(SUM(remaining_cost_paisa),0) AS investment_paisa FROM owned_inventory WHERE owner_id=?",owner);
        var sales=jdbc.queryForMap("SELECT COALESCE(SUM(s.revenue_paisa),0) AS revenue_paisa,COALESCE(SUM(s.profit_paisa),0) AS profit_paisa,COALESCE(SUM(CASE WHEN s.profit_paisa IS NULL THEN 1 ELSE 0 END),0) AS incomplete_sales FROM owned_sales s JOIN owned_inventory b ON b.id=s.stock_id WHERE b.owner_id=?",owner);
        result.putAll(sales);
        result.put("outstanding_paisa",jdbc.queryForObject("SELECT COALESCE(SUM(e.amount_paisa),0) FROM owned_expenses e JOIN owned_inventory b ON b.id=e.stock_id WHERE b.owner_id=? AND e.paid=0",Long.class,owner));
        return result;
    }
    @Override public List<Map<String,Object>> stocks(String owner,int page) {
        return jdbc.queryForList("SELECT s.*,p.name AS product_name,COALESCE(l.name,u.code) AS storage_name,u.warehouse_id FROM owned_inventory s JOIN products p ON p.id=s.product_id LEFT JOIN personal_locations l ON l.id=s.location_id LEFT JOIN storage_units u ON u.id=s.unit_id WHERE s.owner_id=? ORDER BY s.created_at DESC,s.id LIMIT 20 OFFSET ?",owner,page*20);
    }
    @Override public long locationOccupancy(String id) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(remaining_grams),0) FROM owned_inventory WHERE location_id=?",Long.class,id);
    }
    @Override public void insertStock(Map<String,Object> values) {
        insert("owned_inventory",values);
    }
    @Override public void updateStock(String id,long remaining,long cost,boolean complete) {
        jdbc.update("UPDATE owned_inventory SET remaining_grams=?,remaining_cost_paisa=?,costs_complete=?,version=version+1 WHERE id=?",remaining,cost,complete?1:0,id);
    }
    private String table(String kind) {
        return switch(kind) {
            case "conditions"->"owned_conditions";
            case "expenses"->"owned_expenses";
            case "sales"->"owned_sales";
            case "movements"->"owned_movements";
            case "warehouse-expenses"->"warehouse_expenses";
            case "projections"->"v3_projections";
            case "jobs"->"v3_ai_jobs";
            case "notifications"->"v3_notifications";
            default->throw new IllegalArgumentException("Unknown ledger");
        }
        ;
    }
    @Override public List<Map<String,Object>> ledgerHistory(String stock,String kind) {
        // The kind-to-table allowlist is shared with the existing history adapter.
        return jdbc.queryForList("SELECT * FROM "+table(kind)+" WHERE stock_id=? ORDER BY created_at DESC,rowid DESC",stock);
    }
    @Override public List<Map<String,Object>> history(String stock,String kind) {
        if(!Set.of("conditions","expenses","sales","movements").contains(kind)) throw new IllegalArgumentException("Unknown history");
        return jdbc.queryForList("SELECT * FROM "+table(kind)+" WHERE stock_id=? ORDER BY "+(kind.equals("conditions")?"observed_at":"created_at")+" DESC,rowid DESC LIMIT 100",stock);
    }
    @Override public void append(String kind,Map<String,Object> values) {
        if(kind.equals("notifications")) {
            jdbc.update("INSERT INTO v3_notifications(id,owner_id,subject_id,kind,message,created_at) VALUES(?,?,?,?,?,?) ON CONFLICT(owner_id,subject_id,kind) DO NOTHING",values.get("id"),values.get("owner_id"),values.get("subject_id"),values.get("kind"),values.get("message"),values.get("created_at"));
        }
        else insert(table(kind),values);
    }
    @Override public List<Map<String,Object>> warehouses(String owner) {
        return jdbc.queryForList("SELECT w.id,w.name,w.location FROM warehouse_ownership o JOIN warehouses w ON w.id=o.warehouse_id JOIN warehouse_assignments a ON a.warehouse_id=w.id AND a.user_id=o.owner_id WHERE o.owner_id=? AND w.active=1 ORDER BY w.name",owner);
    }
    @Override public List<Map<String,Object>> assignedWarehouses(String operator) {
        return jdbc.queryForList(
            "SELECT w.id,w.name,w.location,w.active FROM warehouses w "
            + "JOIN warehouse_assignments a ON a.warehouse_id=w.id "
            + "WHERE a.user_id=? ORDER BY w.name,w.id",operator);
    }
    @Override public boolean owns(String owner,String warehouse) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM warehouse_ownership o JOIN warehouse_assignments a ON a.warehouse_id=o.warehouse_id AND a.user_id=o.owner_id WHERE o.owner_id=? AND o.warehouse_id=?",Integer.class,owner,warehouse)>0;
    }
    @Override public void grant(String warehouse,String owner,String admin,String at) {
        jdbc.update("INSERT INTO warehouse_ownership VALUES(?,?,?,?)",warehouse,owner,admin,at);
    }
    @Override public Map<String,Object> warehouseSummary(String warehouse) {
        var result=jdbc.queryForMap("SELECT (SELECT COALESCE(SUM(t.amount_paisa),0) FROM invoice_items t JOIN invoices i ON i.id=t.invoice_id WHERE i.warehouse_id=? AND i.status='ISSUED') AS invoiced_paisa,(SELECT COALESCE(SUM(p.amount_paisa),0) FROM invoice_payments p JOIN invoices i ON i.id=p.invoice_id WHERE i.warehouse_id=?) AS received_paisa,(SELECT COALESCE(SUM(amount_paisa),0) FROM warehouse_expenses WHERE warehouse_id=?) AS expense_paisa",warehouse,warehouse,warehouse);
        result.put("submittedRequests",jdbc.queryForObject("SELECT COUNT(*) FROM storage_requests WHERE warehouse_id=? AND status='SUBMITTED'",Long.class,warehouse));
        result.put("approvedReceiving",jdbc.queryForObject("SELECT COUNT(*) FROM storage_requests WHERE warehouse_id=? AND status='APPROVED'",Long.class,warehouse));
        result.put("recordedConditionConcerns",jdbc.queryForObject("SELECT COUNT(*) FROM storage_batches b JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id WHERE r.warehouse_id=? AND b.remaining_grams>0 AND (SELECT q.condition FROM quality_inspections q WHERE q.batch_id=b.id ORDER BY q.inspected_at DESC,q.rowid DESC LIMIT 1) IN('AT_RISK','SPOILED')",Long.class,warehouse));
        return result;
    }
    @Override public List<Map<String,Object>> warehouseExpenses(String warehouse) {
        return jdbc.queryForList("SELECT * FROM warehouse_expenses WHERE warehouse_id=? ORDER BY spent_on DESC,id LIMIT 100",warehouse);
    }
    @Override public Map<String,Object> projection(String id) {
        return required(jdbc.queryForList("SELECT * FROM v3_projections WHERE id=?",id));
    }
    @Override public Map<String,Object> latestProjection(String stock) {
        var rows=jdbc.queryForList("SELECT * FROM v3_projections WHERE stock_id=? AND kind='SELL_TIMING' ORDER BY created_at DESC,rowid DESC LIMIT 1",stock);
        return rows.isEmpty()?null:rows.get(0);
    }
    @Override public Map<String,Object> job(String id) {
        return required(jdbc.queryForList("SELECT * FROM v3_ai_jobs WHERE id=?",id));
    }
    @Override public List<Map<String,Object>> jobs(String actor,String type,String subject) {
        return jdbc.queryForList("SELECT * FROM v3_ai_jobs WHERE actor_id=? AND subject_type=? AND subject_id=? ORDER BY created_at DESC,id DESC LIMIT 20",actor,type,subject);
    }
    @Override public Map<String,Object> cachedJob(String actor,String fingerprint,String now) {
        var rows=jdbc.queryForList("SELECT * FROM v3_ai_jobs WHERE actor_id=? AND fingerprint=? AND status='GENERATED' AND expires_at>? ORDER BY created_at DESC LIMIT 1",actor,fingerprint,now);
        return rows.isEmpty()?null:rows.get(0);
    }
    @Override public long hourlyJobs(String actor,String since) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM v3_ai_jobs WHERE actor_id=? AND created_at>?",Long.class,actor,since);
    }
    @Override public void abandonJobs(String now) {
        jdbc.update("UPDATE v3_ai_jobs SET status='ABANDONED' WHERE status='PENDING' AND expires_at<?",now);
    }
    @Override public void finishJob(String id,String status,String result,String expiresAt) {
        jdbc.update("UPDATE v3_ai_jobs SET status=?,result_json=?,expires_at=? WHERE id=? AND status='PENDING'",status,result,expiresAt,id);
    }
    @Override public List<Map<String,Object>> notifications(String owner) {
        return jdbc.queryForList("SELECT * FROM v3_notifications WHERE owner_id=? ORDER BY created_at DESC LIMIT 50",owner);
    }
}
