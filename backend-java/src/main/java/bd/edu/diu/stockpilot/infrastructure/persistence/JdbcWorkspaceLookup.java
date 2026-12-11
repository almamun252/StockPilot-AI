package bd.edu.diu.stockpilot.infrastructure.persistence;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import bd.edu.diu.stockpilot.repository.WorkspaceLookup;
/** Parameterized, bounded name lookups expose only catalogs or the actor's existing resource scope. */
public final class JdbcWorkspaceLookup implements WorkspaceLookup {
    private final JdbcTemplate jdbc;
    public JdbcWorkspaceLookup(JdbcTemplate jdbc){
        this.jdbc=jdbc;
    }
    // Polymorphism supplies the lookup contract using parameterized, scoped SQL.
    @Override
    public List<Map<String,Object>> find(String actor,String role,String kind,String query,int page,int size){
        boolean customer=Set.of("FARMER","TRADER").contains(role),operator=Set.of("WAREHOUSE_MANAGER","WAREHOUSE_STAFF").contains(role),admin=role.equals("SYSTEM_ADMIN");
        List<Object> args=new ArrayList<>();
        String scope;
        if(customer){
            scope="r.owner_id=?";
            args.add(actor);
        }
        else if(operator){
            scope="EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=r.warehouse_id AND a.user_id=?)";
            args.add(actor);
        }
        else{
            scope="0=1";
        }
        String joined=" FROM storage_batches b JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id JOIN products p ON p.id=r.product_id JOIN warehouses w ON w.id=r.warehouse_id";
        String sql;
        switch(kind){
            case "product" -> {
                args.clear();
                sql="SELECT id,name AS label,NULL AS quantity FROM products";
            }
            case "category" -> {
                args.clear();
                sql="SELECT id,name AS label,NULL AS quantity FROM product_categories";
            }
            case "warehouse" -> {
                args.clear();
                sql="SELECT id,name||' · '||location AS label,NULL AS quantity FROM warehouses";
            }
            case "unit" -> {
                args.clear();
                sql="SELECT s.id,s.code||' · '||COALESCE(w.name,'Unassigned') AS label,NULL AS quantity FROM storage_units s LEFT JOIN warehouses w ON w.id=s.warehouse_id";
            }
            case "market" -> {
                args.clear();
                sql="SELECT id,name||' · '||district AS label,NULL AS quantity FROM market_locations";
            }
            case "batch" -> sql="SELECT b.id,p.name||' · '||w.name||' · SP-'||upper(substr(b.id,-6)) AS label,b.remaining_grams AS quantity"+joined+" WHERE "+scope;
            case "request" -> sql="SELECT r.id,p.name||' · '||w.name||' · '||r.status||' · SP-'||upper(substr(r.id,-6)) AS label,r.requested_grams AS quantity FROM storage_requests r JOIN products p ON p.id=r.product_id JOIN warehouses w ON w.id=r.warehouse_id WHERE "+scope;
            case "release" -> sql="SELECT x.id,p.name||' · '||w.name||' · '||substr(x.released_at,1,10)||' · SP-'||upper(substr(x.id,-6)) AS label,x.quantity_grams AS quantity FROM stock_releases x JOIN storage_batches b ON b.id=x.batch_id JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id JOIN products p ON p.id=r.product_id JOIN warehouses w ON w.id=r.warehouse_id WHERE "+scope;
            case "intent" -> sql="SELECT x.id,p.name||' · '||x.status||' · SP-'||upper(substr(x.id,-6)) AS label,q.quantity_grams AS quantity FROM sale_intents x JOIN withdrawal_requests q ON q.id=x.withdrawal_id JOIN storage_batches b ON b.id=q.batch_id JOIN stock_deposits d ON d.id=b.deposit_id JOIN storage_requests r ON r.id=d.request_id JOIN products p ON p.id=r.product_id WHERE "+scope;
            case "invoice" -> {
                if(!customer && !role.equals("WAREHOUSE_MANAGER")){
                    return List.of();
                }
                sql="SELECT i.id,'Bill '||upper(substr(i.id,-6))||' · '||w.name||' · '||i.status AS label,NULL AS quantity FROM invoices i JOIN warehouses w ON w.id=i.warehouse_id WHERE "+(customer?"i.owner_id=?":"EXISTS(SELECT 1 FROM warehouse_assignments a WHERE a.warehouse_id=i.warehouse_id AND a.user_id=?)");
            }
            case "person" -> {
                args.clear();
                String where=admin?"1=1":customer?"u.id=?":"(u.id=? OR EXISTS(SELECT 1 FROM storage_requests r JOIN warehouse_assignments a ON a.warehouse_id=r.warehouse_id WHERE r.owner_id=u.id AND a.user_id=?))";
                if(!admin){
                    args.add(actor);
                    if(!customer){
                        args.add(actor);
                    }
                }
                sql="SELECT u.id,u.display_name||' · '||u.role AS label,NULL AS quantity FROM users u WHERE "+where;
            }
            case "forecast" -> {
                args.clear();
                sql="SELECT f.id,p.name||' · '||m.name||' · '||f.algorithm||' · '||f.target_on||' · '||f.provenance AS label,NULL AS quantity FROM market_forecasts f JOIN products p ON p.id=f.product_id JOIN market_locations m ON m.id=f.market_id";
            }
            default -> throw new IllegalArgumentException("Unknown lookup type");
        }
        args.add(query.toLowerCase(Locale.ROOT));
        args.add(query);
        args.add(size);
        args.add(page*size);
        return jdbc.query("SELECT * FROM ("+sql+") options WHERE (instr(lower(label),?)>0 OR id=?) ORDER BY label,id LIMIT ? OFFSET ?",(row,index)->{
            String label=row.getString("label");
            long quantity=row.getLong("quantity");
            if(!row.wasNull()){
                label+=" · "+BigDecimal.valueOf(quantity,3).stripTrailingZeros().toPlainString()+" kg";
            }
            return Map.<String,Object>of("id",row.getString("id"),"label",label);
        }
        ,args.toArray());
    }
}
