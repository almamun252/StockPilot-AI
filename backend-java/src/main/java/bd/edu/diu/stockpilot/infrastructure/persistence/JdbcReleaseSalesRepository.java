package bd.edu.diu.stockpilot.infrastructure.persistence;
import bd.edu.diu.stockpilot.repository.ReleaseSalesRepository;
import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class JdbcReleaseSalesRepository implements ReleaseSalesRepository {
    private final JdbcTemplate jdbc;
    private static final String BATCH_JOIN=" JOIN storage_batches b ON b.id=w.batch_id JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id";
    private static final String CONTEXT=",r.owner_id,r.warehouse_id,r.product_id";
    public JdbcReleaseSalesRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private Map<String,Object> required(List<Map<String,Object>> rows) {
        if (rows.isEmpty()) { throw new AccountException(AccountException.Kind.NOT_FOUND,"Release or sale resource not found"); }
        return rows.get(0);
    }
    @Override public Map<String,Object> withdrawal(String id) {
        return required(jdbc.queryForList("SELECT w.*"+CONTEXT+" FROM withdrawal_requests w"+BATCH_JOIN+" WHERE w.id=?",id));
    }
    @Override public Map<String,Object> release(String id) {
        return required(jdbc.queryForList("SELECT x.*,w.requested_at,w.approved_at,w.approved_by"+CONTEXT+" FROM stock_releases x JOIN withdrawal_requests w ON w.id=x.withdrawal_id"+BATCH_JOIN+" WHERE x.id=?",id));
    }
    @Override public Map<String,Object> intent(String id) { return required(jdbc.queryForList("SELECT * FROM sale_intents WHERE id=?",id)); }
    @Override public Optional<Map<String,Object>> pendingIntent(String id) { return jdbc.queryForList("SELECT * FROM sale_intents WHERE withdrawal_id=? AND status='PENDING'",id).stream().findFirst(); }
    @Override public List<Map<String,Object>> releases(String batch) {
        // Legacy fixtures before V006 have no releases; production always migrates to current.
        if (jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name='stock_releases'",Integer.class)==0) { return List.of(); }
        return jdbc.queryForList("SELECT x.*,w.requested_at,w.approved_at,w.approved_by FROM stock_releases x JOIN withdrawal_requests w ON w.id=x.withdrawal_id WHERE x.batch_id=? ORDER BY x.version_before",batch);
    }
    @Override public List<Map<String,Object>> salesForRelease(String id) { return jdbc.queryForList("SELECT * FROM sales_transactions WHERE release_id=? ORDER BY sequence_number",id); }
    @Override public Map<String,Object> sale(String id) {
        return required(jdbc.queryForList("SELECT s.*,x.withdrawal_id,x.batch_id"+CONTEXT+" FROM sales_transactions s JOIN stock_releases x ON x.id=s.release_id JOIN withdrawal_requests w ON w.id=x.withdrawal_id"+BATCH_JOIN+" WHERE s.id=?",id));
    }
    private long grams(BigDecimal value) { return value.movePointRight(3).longValueExact(); }
    private long paisa(BigDecimal value) { return value.movePointRight(2).longValueExact(); }
    private void event(String id,String from,String to,String actor,String reason,Instant at) {
        Long next=jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number),0)+1 FROM withdrawal_events WHERE withdrawal_id=?",Long.class,id);
        jdbc.update("INSERT INTO withdrawal_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),id,from,to,actor,at.toString(),reason,next);
    }
    @Override public void saveWithdrawal(WithdrawalRequest w,String actor,Instant at) {
        jdbc.update("INSERT INTO withdrawal_requests(id,batch_id,requested_by,quantity_grams,status,requested_at) VALUES (?,?,?,?,?,?)",
                w.getId(),w.getBatch().getId(),actor,grams(w.getQuantityKg()),w.getStatus().name(),at.toString());
        event(w.getId(),"NONE","SUBMITTED",actor,"Customer withdrawal request",at);
    }
    @Override public void transition(String id,String oldStatus,WithdrawalStatus status,String actor,String reason,Instant at) {
        if (jdbc.update("UPDATE withdrawal_requests SET status=?,approved_by=CASE WHEN ?='APPROVED' THEN ? ELSE approved_by END,approved_at=CASE WHEN ?='APPROVED' THEN ? ELSE approved_at END,decision_reason=? WHERE id=? AND status=?",
                status.name(),status.name(),actor,status.name(),at.toString(),reason,id,oldStatus)!=1) { throw new AccountException(AccountException.Kind.CONFLICT,"Withdrawal state changed"); }
        event(id,oldStatus,status.name(),actor,reason,at);
    }
    @Override public void saveIntent(SaleIntent intent,String owner,String buyer) {
        jdbc.update("INSERT INTO sale_intents VALUES (?,?,?,?,?,?,?,?,?)",intent.getId(),intent.getWithdrawal().getId(),owner,"PENDING",paisa(intent.getRevenue()),
                paisa(intent.getTransportCost()),paisa(intent.getOtherCost()),buyer,intent.getSubmittedAt().toString());
    }
    @Override public void cancelIntent(String id) { jdbc.update("UPDATE sale_intents SET status='CANCELLED' WHERE id=? AND status='PENDING'",id); }
    @Override public void saveRelease(StockRelease release,long versionBefore) {
        StorageBatch b=release.getBatch();
        jdbc.update("INSERT INTO stock_releases VALUES (?,?,?,?,?,?,?,?,?,?)",release.getId(),release.getWithdrawal().getId(),b.getId(),grams(release.getQuantityKg()),
                release.getReleasedBy(),release.getReleasedAt().toString(),versionBefore,grams(b.getRemainingKg()),paisa(release.getInitialCost()),paisa(release.getStorageCost()));
        if (jdbc.update("UPDATE storage_batches SET remaining_grams=?,billed_until=?,version=version+1 WHERE id=? AND version=?",
                grams(b.getRemainingKg()),b.getBilledUntil().toString(),b.getId(),versionBefore)!=1) { throw new AccountException(AccountException.Kind.CONFLICT,"Batch changed"); }
        jdbc.update("INSERT INTO stock_movements VALUES (?,?,?,NULL,?,?,?)",UUID.randomUUID().toString(),b.getId(),"RELEASE",release.getId(),grams(release.getQuantityKg()),release.getReleasedAt().toString());
    }
    @Override public void saveSale(SalesTransaction s,String actor,String buyer) {
        Long sequence=jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number),0)+1 FROM sales_transactions WHERE release_id=?",Long.class,s.getRelease().getId());
        jdbc.update("INSERT INTO sales_transactions VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",s.getId(),s.getRelease().getId(),s.getIntentId(),s.getOrigin().name(),grams(s.getQuantityKg()),
                paisa(s.getRevenue()),paisa(s.getTransportCost()),paisa(s.getOtherCost()),s.getSoldAt().toString(),actor,buyer,paisa(s.getInitialCost()),paisa(s.getStorageCost()),sequence);
        if (s.getIntentId()!=null) { jdbc.update("UPDATE sale_intents SET status='EXECUTED' WHERE id=? AND status='PENDING'",s.getIntentId()); }
    }
    private String scope(boolean owner) { return owner ? "r.owner_id=?" : "EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=r.warehouse_id AND a.user_id=?)"; }
    @Override public List<Map<String,Object>> list(String kind,String actor,boolean owner,String warehouse,String batch,String status,int page,int size) {
        String select,from,order;
        switch(kind) {
            case "withdrawals" -> { select="w.id"; from="FROM withdrawal_requests w"; order="w.requested_at DESC,w.id"; }
            case "releases" -> { select="x.id"; from="FROM stock_releases x JOIN withdrawal_requests w ON w.id=x.withdrawal_id"; order="x.released_at DESC,x.id"; }
            case "sales" -> { select="s.id"; from="FROM sales_transactions s JOIN stock_releases x ON x.id=s.release_id JOIN withdrawal_requests w ON w.id=x.withdrawal_id"; order="s.sold_at DESC,s.id"; }
            default -> throw new IllegalArgumentException("Invalid history kind");
        }
        List<Object> args=new ArrayList<>(); args.add(actor); String where=" WHERE "+scope(owner);
        if (warehouse!=null) { where+=" AND r.warehouse_id=?"; args.add(warehouse); }
        if (batch!=null) { where+=" AND b.id=?"; args.add(batch); }
        if (status!=null && kind.equals("withdrawals")) { WithdrawalStatus.valueOf(status); where+=" AND w.status=?"; args.add(status); }
        args.add(size); args.add(Math.multiplyExact(page,size));
        return jdbc.queryForList("SELECT "+select+" AS id "+from+BATCH_JOIN+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",args.toArray());
    }
    @Override public Map<String,Object> totals(String actor,boolean owner,String warehouse) {
        List<Object> args=new ArrayList<>(); args.add(actor); if (warehouse!=null) { args.add(warehouse); }
        return jdbc.queryForMap("SELECT COALESCE(SUM(s.revenue_paisa),0) AS revenue,COALESCE(SUM(s.initial_cost_paisa),0) AS initial,COALESCE(SUM(s.storage_cost_paisa),0) AS storage,"+
                "COALESCE(SUM(s.transport_paisa),0) AS transport,COALESCE(SUM(s.other_cost_paisa),0) AS other,COALESCE(SUM(s.quantity_grams),0) AS grams "+
                "FROM sales_transactions s JOIN stock_releases x ON x.id=s.release_id JOIN withdrawal_requests w ON w.id=x.withdrawal_id"+BATCH_JOIN+
                " WHERE "+scope(owner)+(warehouse==null ? "" : " AND r.warehouse_id=?"),args.toArray());
    }
    @Override public BigDecimal unallocatedFees(String owner,String warehouse) {
        return BigDecimal.valueOf(jdbc.queryForObject("SELECT COALESCE(SUM(it.amount_paisa),0) FROM invoice_items it JOIN invoices i ON i.id=it.invoice_id WHERE i.owner_id=? AND i.warehouse_id=? AND i.status='ISSUED' AND it.kind='HANDLING' AND it.batch_id IS NULL",Long.class,owner,warehouse),2);
    }
    @Override public BigDecimal scopedFees(String actor,boolean owner,String warehouse) {
        List<Object> args=new ArrayList<>(); args.add(actor); if (warehouse!=null) { args.add(warehouse); }
        return BigDecimal.valueOf(jdbc.queryForObject("SELECT COALESCE(SUM(it.amount_paisa),0) FROM invoice_items it JOIN invoices i ON i.id=it.invoice_id WHERE i.status='ISSUED' AND it.kind='HANDLING' AND it.batch_id IS NULL AND "+
                (owner ? "i.owner_id=?" : "EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=i.warehouse_id AND a.user_id=?)")+
                (warehouse==null ? "" : " AND i.warehouse_id=?"),Long.class,args.toArray()),2);
    }
    @Override public List<Map<String,Object>> history(String id) { return jdbc.queryForList("SELECT from_status,to_status,actor_id,occurred_at,reason FROM withdrawal_events WHERE withdrawal_id=? ORDER BY sequence_number",id); }
    @Override public List<Map<String,Object>> customerInvoices(String owner,String warehouse) {
        return jdbc.queryForList("SELECT i.id,i.issued_at,(SELECT COALESCE(SUM(amount_paisa),0) FROM invoice_items WHERE invoice_id=i.id) AS total_paisa,"+
                "(SELECT COALESCE(SUM(amount_paisa),0) FROM invoice_payments WHERE invoice_id=i.id) AS paid_paisa FROM invoices i WHERE owner_id=? AND warehouse_id=? AND status='ISSUED' ORDER BY issued_at,id",owner,warehouse);
    }
}
