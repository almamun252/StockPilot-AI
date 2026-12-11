package bd.edu.diu.stockpilot.infrastructure.demo;

import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;
import java.util.*;

/** Demo-only cosmetic upgrade. Exact seed identities and immutable creation evidence are required. */
public final class DemoDisplayNames {
    public static final List<String> FARMERS=List.of("Rahima Khatun","Karim Uddin","Ayesha Begum","Hasan Ali","Mina Akter","Jamal Hossain","Salma Begum","Rafiq Uddin","Nasima Khatun","Babul Miah");
    public static final List<String> TRADERS=List.of("Imran Hossain","Tanvir Ahmed","Farzana Rahman","Sabbir Islam","Rezaul Karim");
    public static final List<String> MANAGERS=List.of("Arif Rahman","Saiful Islam");
    public static final List<String> STAFF=List.of("Kamal Hossain","Shirin Akter","Masud Rana");
    private final JdbcTemplate jdbc;
    private final String administrator;
    private final String historicalAt;
    public DemoDisplayNames(JdbcTemplate jdbc,String initializedOn) {
        this.jdbc=jdbc;
        historicalAt=LocalDate.parse(initializedOn).minusDays(30).atTime(12,0).atZone(ZoneId.of("Asia/Dhaka")).toInstant().toString();
        var admins=jdbc.queryForList("SELECT id FROM users WHERE email='admin@stockpilot.demo' AND role='SYSTEM_ADMIN' AND created_at=?",historicalAt);
        administrator=admins.isEmpty()?null:admins.get(0).get("id").toString();
    }
    public void apply() {
        if(administrator==null) return;
        jdbc.execute("CREATE TABLE IF NOT EXISTS demo_display_name_changes(entity_type TEXT NOT NULL,entity_id TEXT NOT NULL,original_name TEXT NOT NULL,display_name TEXT NOT NULL,PRIMARY KEY(entity_type,entity_id)) STRICT");
        user("admin@stockpilot.demo","SYSTEM_ADMIN","Demo Administrator (Synthetic)","Nadia Rahman");
        for(int i=0;i<MANAGERS.size();i++) user(i==0?"manager@stockpilot.demo":"manager2@stockpilot.demo","WAREHOUSE_MANAGER","Synthetic Manager "+(i+1),MANAGERS.get(i));
        for(int i=0;i<STAFF.size();i++) user(i==0?"staff@stockpilot.demo":"staff"+(i+1)+"@stockpilot.demo","WAREHOUSE_STAFF","Synthetic Staff "+(i+1),STAFF.get(i));
        String[] oldFarmers={"Rahima","Karim","Ayesha","Hasan","Mina","Jamal","Salma","Rafiq","Nasima","Babul"};
        for(int i=0;i<FARMERS.size();i++) {
            String email=i==0?"farmer@stockpilot.demo":"farmer"+(i+1)+"@stockpilot.demo";
            user(email,"FARMER",oldFarmers[i]+" (Synthetic Farmer)",FARMERS.get(i));
            user(email,"FARMER","Synthetic Farmer "+(i+1),FARMERS.get(i));
        }
        for(int i=0;i<TRADERS.size();i++) user(i==0?"trader@stockpilot.demo":"trader"+(i+1)+"@stockpilot.demo","TRADER","Synthetic Trader "+(i+1),TRADERS.get(i));
        for(String name:List.of("Cereals","Vegetables","Pulses","Fruit","Spices")) catalog("product_categories","P05_CATEGORY","Synthetic university dataset",name+" (Demo)",name);
        for(String name:List.of("Rice","Potato","Onion","Garlic","Wheat","Maize","Lentils","Tomato","Mango","Ginger","Turmeric","Chilli","Cabbage","Eggplant","Chickpea")) {
            catalog("products","P05_PRODUCT","SYNTHETIC: illustrative conditions, not agricultural safety guidance",name+" (Demo)",name);
            catalog("products","P05_PRODUCT","SYNTHETIC: illustrative conditions, not agricultural safety guidance","Demo "+name,name);
        }
        for(String region:List.of("Tangail","Bogura","Rangpur")) catalog("warehouses","P05_WAREHOUSE","SYNTHETIC university warehouse","Demo "+region+" Harvest Hub (Fictional)",region+" Harvest Hub");
        for(String city:List.of("Dhaka","Tangail","Bogura","Rangpur","Rajshahi","Dinajpur","Chattogram","Mymensingh")) market(city);
        if(tableExists("personal_locations") && tableExists("warehouse_ownership")) {
            location("farmer@stockpilot.demo","Synthetic farm home storeroom","Farm Home Storeroom");
            location("trader@stockpilot.demo","Synthetic trader storeroom","Trader Storeroom");
        }
    }
    private boolean tableExists(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name=?",Integer.class,table)>0;
    }
    private void user(String email,String role,String oldName,String newName) {
        var rows=jdbc.queryForList("SELECT id FROM users WHERE email=? AND role=? AND created_at=? AND display_name=?",email,role,historicalAt,oldName);
        for(var row:rows) rename("users","display_name",row.get("id").toString(),oldName,newName);
    }
    private void catalog(String table,String operation,String description,String oldName,String newName) {
        // Table/column fragments are private constants; request data never enters SQL identifiers.
        var rows=jdbc.queryForList("SELECT s.id FROM "+table+" s WHERE s.name=? AND s.description=? AND EXISTS(SELECT 1 FROM audit_events a WHERE a.entity_id=s.id AND a.operation=? AND a.actor_id=? AND a.occurred_at=?)",oldName,description,operation,administrator,historicalAt);
        for(var row:rows) rename(table,"name",row.get("id").toString(),oldName,newName);
    }
    private void market(String city) {
        String oldName=(city+" Demo Bazaar (Fictional)").toLowerCase(Locale.ROOT);
        var rows=jdbc.queryForList("SELECT m.id FROM market_locations m WHERE m.name=? AND m.location='synthetic demonstration location' AND m.created_by=? AND EXISTS(SELECT 1 FROM quality_inspections q JOIN users inspector ON inspector.id=q.inspector_id WHERE q.inspected_at=m.created_at AND q.notes='Synthetic current quality observation' AND inspector.created_at=?)",oldName,administrator,historicalAt);
        for(var row:rows) rename("market_locations","name",row.get("id").toString(),oldName,(city+" Bazaar").toLowerCase(Locale.ROOT));
    }
    private void location(String email,String oldName,String newName) {
        // V3 seed operations share the exact frozen instant of the original explicit ownership grant.
        var rows=jdbc.queryForList("SELECT l.id FROM personal_locations l JOIN users u ON u.id=l.owner_id WHERE u.email=? AND u.created_at=? AND l.name=? AND EXISTS(SELECT 1 FROM audit_events a JOIN warehouse_ownership o ON o.granted_at=a.occurred_at JOIN users manager ON manager.id=o.owner_id WHERE a.entity_id=l.id AND a.operation='V3_LOCATION' AND a.actor_id=l.owner_id AND o.granted_by=? AND manager.email='manager@stockpilot.demo')",email,historicalAt,oldName,administrator);
        for(var row:rows) rename("personal_locations","name",row.get("id").toString(),oldName,newName);
    }
    private void rename(String table,String column,String id,String oldName,String newName) {
        if(jdbc.queryForObject("SELECT COUNT(*) FROM demo_display_name_changes WHERE entity_type=? AND entity_id=?",Integer.class,table,id)>0) return;
        // Avoid collisions with a genuine user-created category/product/location using the desired name.
        if(jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE lower("+column+")=lower(?) AND id!=?",Integer.class,newName,id)>0) return;
        if(jdbc.update("UPDATE "+table+" SET "+column+"=? WHERE id=? AND "+column+"=?",newName,id,oldName)==1) {
            jdbc.update("INSERT INTO demo_display_name_changes VALUES(?,?,?,?)",table,id,oldName,newName);
            jdbc.update("INSERT INTO audit_events VALUES(?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),administrator,"DEMO_DISPLAY_NAME","DEMO_PRESENTATION",id,Instant.now().toString(),UUID.randomUUID().toString(),"Known seeded demo display label updated; identity and business records preserved");
        }
    }
}
