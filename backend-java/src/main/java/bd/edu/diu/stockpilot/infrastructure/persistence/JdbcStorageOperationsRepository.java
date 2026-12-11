package bd.edu.diu.stockpilot.infrastructure.persistence;
import bd.edu.diu.stockpilot.repository.StorageOperationsRepository;
import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.storage.QualityInspection;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class JdbcStorageOperationsRepository implements StorageOperationsRepository {
    private final JdbcTemplate jdbc;
    public JdbcStorageOperationsRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Override public void complete(String actor,String operation,String key,String hash,String result,Instant at) {
        String entityType=operation.startsWith("P10_") ? "AI_ADVISOR" : operation.startsWith("P09_") ? "MARKET_FORECAST" : operation.startsWith("P08_") ? "WITHDRAWAL_SALE" : "BILLING_QUALITY";
        jdbc.update("INSERT INTO audit_events VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),actor,operation,entityType,result,at.toString(),UUID.randomUUID().toString(),"Authorized storage operation completed");
        jdbc.update("INSERT INTO idempotency_requests VALUES (?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),actor,operation,key,hash,entityType,result,at.toString());
    }
    @Override public Map<String,Object> financialTotals(String actor,String mode,String warehouse) {
        String scope=switch(mode) { case "CUSTOMER" -> "i.owner_id=?"; case "MANAGER" -> "EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=i.warehouse_id AND a.user_id=?)"; case "ADMIN" -> "1=1"; default -> throw new IllegalArgumentException("Invalid summary scope"); };
        List<Object> args=new ArrayList<>(); if (!mode.equals("ADMIN")) { args.add(actor); } if (warehouse!=null) { args.add(warehouse); }
        return jdbc.queryForMap("SELECT COALESCE(SUM(issued),0) AS issued,COALESCE(SUM(collected),0) AS collected,COALESCE(SUM(storage),0) AS storage,COALESCE(SUM(handling),0) AS handling FROM ("+
                "SELECT (SELECT COALESCE(SUM(amount_paisa),0) FROM invoice_items WHERE invoice_id=i.id) AS issued,"+
                "(SELECT COALESCE(SUM(amount_paisa),0) FROM invoice_payments WHERE invoice_id=i.id) AS collected,"+
                "(SELECT COALESCE(SUM(amount_paisa),0) FROM invoice_items WHERE invoice_id=i.id AND kind='STORAGE') AS storage,"+
                "(SELECT COALESCE(SUM(amount_paisa),0) FROM invoice_items WHERE invoice_id=i.id AND kind='HANDLING') AS handling "+
                "FROM invoices i WHERE i.status='ISSUED' AND "+scope+(warehouse==null ? "" : " AND i.warehouse_id=?")+")",args.toArray());
    }
    @Override public Map<String,Object> invoice(String id) {
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM invoices WHERE id=?",id);
        if (rows.isEmpty()) { throw new AccountException(AccountException.Kind.NOT_FOUND,"Invoice not found"); }
        return rows.get(0);
    }
    private String scope(boolean owner) { return owner ? "i.owner_id=?" : "EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=i.warehouse_id AND a.user_id=?)"; }
    @Override public List<Map<String,Object>> invoices(String actor,boolean owner,String warehouse,int page,int size) {
        return jdbc.queryForList("SELECT i.* FROM invoices i WHERE "+scope(owner)+(warehouse==null ? "" : " AND i.warehouse_id=?")+" ORDER BY i.created_at DESC,i.id LIMIT ? OFFSET ?",
                warehouse==null ? new Object[]{actor,size,Math.multiplyExact(page,size)} : new Object[]{actor,warehouse,size,Math.multiplyExact(page,size)});
    }
    @Override public List<Map<String,Object>> items(String id) { return jdbc.queryForList("SELECT * FROM invoice_items WHERE invoice_id=? ORDER BY rowid",id); }
    @Override public List<Map<String,Object>> payments(String id) { return jdbc.queryForList("SELECT * FROM invoice_payments WHERE invoice_id=? ORDER BY paid_at,rowid",id); }
    @Override public List<Map<String,Object>> charges(String id) { return jdbc.queryForList("SELECT * FROM storage_charges WHERE batch_id=? ORDER BY starts_at,id",id); }
    @Override public List<String> uninvoicedChargeIds(String batch) { return jdbc.query("SELECT c.id FROM storage_charges c WHERE c.batch_id=? AND NOT EXISTS(SELECT 1 FROM invoice_items it WHERE it.charge_id=c.id) ORDER BY c.starts_at,c.id",(r,n)->r.getString(1),batch); }
    @Override public List<String> batchIds(String actor,boolean owner,String warehouse) {
        String scope=owner ? "r.owner_id=?" : "EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=r.warehouse_id AND a.user_id=?)";
        return jdbc.query("SELECT b.id FROM storage_batches b JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id WHERE "+scope+
                (warehouse==null ? "" : " AND r.warehouse_id=?")+" ORDER BY b.id",(r,n)->r.getString(1),warehouse==null ? new Object[]{actor} : new Object[]{actor,warehouse});
    }
    @Override public void createRun(String id,String warehouse,Instant cutoff,String actor,Instant at) {
        jdbc.update("INSERT INTO billing_runs VALUES (?,?,?,?,?)",id,warehouse,cutoff.toString(),actor,at.toString());
    }
    @Override public List<String> runInvoices(String run) { return jdbc.query("SELECT id FROM invoices WHERE billing_run_id=? ORDER BY id",(r,n)->r.getString(1),run); }
    @Override public void saveInvoice(Invoice invoice,String run,String actor,Instant at) {
        jdbc.update("INSERT INTO invoices(id,owner_id,warehouse_id,status,currency,created_at,billing_run_id) VALUES (?,?,?,'DRAFT','BDT',?,?)",
                invoice.getId(),invoice.getOwner().getId(),invoice.getWarehouse().getId(),at.toString(),run);
        for (InvoiceItem item:invoice.getItems()) { saveItem(item); }
        if (invoice.getStatus()==bd.edu.diu.stockpilot.domain.enums.InvoiceStatus.ISSUED) { issue(invoice.getId(),actor,invoice.getIssuedAt()); }
    }
    @Override public void saveItem(InvoiceItem item) {
        StorageCharge c=item.getCharge();
        jdbc.update("INSERT INTO invoice_items(id,invoice_id,charge_id,batch_id,description,amount_paisa,kind) VALUES (?,?,?,?,?,?,?)",
                item.getId(),item.getInvoiceId(),c==null ? null : jdbc.queryForObject("SELECT id FROM storage_charges WHERE batch_id=? AND starts_at=? AND ends_at=?",String.class,c.getBatch().getId(),c.getStart().toString(),c.getEnd().toString()),c==null ? null : c.getBatch().getId(),item.getDescription(),paisa(item.getAmount()),c==null ? "HANDLING" : "STORAGE");
    }
    private long paisa(BigDecimal value) { return value.movePointRight(2).longValueExact(); }
    @Override public void issue(String id,String actor,Instant at) {
        jdbc.update("UPDATE invoices SET status='ISSUED',issued_at=?,issued_by=? WHERE id=? AND status='DRAFT'",at.toString(),actor,id);
    }
    @Override public void saveCharge(StorageCharge c) {
        jdbc.update("INSERT INTO storage_charges VALUES (?,?,?,?,?,?)",c.getId(),c.getBatch().getId(),c.getStart().toString(),c.getEnd().toString(),
                c.getQuantityKg().movePointRight(3).longValueExact(),paisa(c.getAmount()));
    }
    @Override public void advanceCursor(String batch,Instant expected,Instant end) {
        if (jdbc.update("UPDATE storage_batches SET billed_until=?,version=version+1 WHERE id=? AND billed_until=?",end.toString(),batch,expected.toString())!=1) {
            throw new AccountException(AccountException.Kind.CONFLICT,"Billing cursor changed");
        }
    }
    @Override public void savePayment(String invoice,InvoicePayment p,String actor) {
        jdbc.update("INSERT INTO invoice_payments VALUES (?,?,?,?,?,?)",p.getId(),invoice,paisa(p.getAmount()),actor,p.getReceiptReference(),p.getPaidAt().toString());
    }
    @Override public List<Map<String,Object>> quality(String batch) {
        return jdbc.queryForList("SELECT * FROM quality_inspections WHERE batch_id=? ORDER BY sequence_number DESC",batch);
    }
    @Override public String saveQuality(QualityInspection q,BigDecimal damaged,LocalDate review) {
        String id=UUID.randomUUID().toString();
        Long sequence=jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number),0)+1 FROM quality_inspections WHERE batch_id=?",Long.class,q.getBatchId());
        jdbc.update("INSERT INTO quality_inspections(id,batch_id,inspector_id,inspected_at,temperature_centi_c,condition,remaining_shelf_days,notes,observed_damaged_grams,review_on,sequence_number) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                id,q.getBatchId(),q.getInspectorId(),q.getInspectedAt().toString(),q.getTemperatureCelsius().movePointRight(2).longValueExact(),q.getCondition().name(),
                q.getRemainingShelfDays(),q.getNotes(),damaged.movePointRight(3).longValueExact(),review==null ? null : review.toString(),sequence);
        return id;
    }
    @Override public void notifyOnce(String recipient,String batch,String kind,String event,String entity,String key,String message,Instant at) {
        jdbc.update("INSERT INTO notifications(id,recipient_id,batch_id,kind,message,created_at,dedupe_key,entity_id,event) VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT(recipient_id,dedupe_key) DO NOTHING",
                UUID.randomUUID().toString(),recipient,batch,kind,message,at.toString(),key,entity,event);
    }
    @Override public void resolveOutstanding(String invoice,Instant at) {
        jdbc.update("UPDATE notifications SET resolved_at=? WHERE entity_id=? AND event='OUTSTANDING' AND resolved_at IS NULL",at.toString(),invoice);
    }
    @Override public List<String> operators(String warehouse) {
        return jdbc.query("SELECT u.id FROM warehouse_assignments a JOIN users u ON u.id=a.user_id WHERE a.warehouse_id=? AND u.status='ACTIVE' AND u.role IN ('WAREHOUSE_STAFF','WAREHOUSE_MANAGER')",(r,n)->r.getString(1),warehouse);
    }
    @Override public List<Map<String,Object>> notifications(String recipient,boolean unread,int page,int size) {
        return jdbc.queryForList("SELECT id,batch_id,kind,event,entity_id,message,created_at,read_at,resolved_at FROM notifications WHERE recipient_id=?"+
                (unread ? " AND read_at IS NULL AND resolved_at IS NULL" : "")+" ORDER BY created_at DESC,id LIMIT ? OFFSET ?",recipient,size,Math.multiplyExact(page,size));
    }
    @Override public long unreadCount(String recipient) { return jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE recipient_id=? AND read_at IS NULL AND resolved_at IS NULL",Long.class,recipient); }
    @Override public void markRead(String recipient,String id,Instant at) {
        if (jdbc.update("UPDATE notifications SET read_at=COALESCE(read_at,?) WHERE id=? AND recipient_id=?",at.toString(),id,recipient)!=1) {
            throw new AccountException(AccountException.Kind.NOT_FOUND,"Notification not found");
        }
    }
}
