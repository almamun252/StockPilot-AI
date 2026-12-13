package bd.edu.diu.stockpilot.infrastructure.persistence;

import bd.edu.diu.stockpilot.service.ProductConversation;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public final class JdbcProductConversations implements ProductConversation.Store {
    private static final TypeReference<Map<String,Object>> OBJECT=new TypeReference<>() {};
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public JdbcProductConversations(JdbcTemplate jdbc,JsonMapper json) {
        this.jdbc=jdbc;
        this.json=json;
    }

    @Override public Map<String,Object> load(String owner,String id) {
        return jdbc.query("SELECT data FROM product_conversations WHERE owner_id=? AND id=?",
            row->row.next()?json.readValue(row.getString(1),OBJECT):null,owner,id);
    }

    @Override public List<Map<String,Object>> list(String owner,String type,String stock) {
        return jdbc.query("""
            SELECT json_remove(data,'$.turns','$.context','$.changeKey','$.contextMarkers') FROM product_conversations
            WHERE owner_id=? AND stock_type=? AND stock_id=?
            ORDER BY json_extract(data,'$.pinned') DESC,updated_at DESC,id LIMIT 100
            """,(row,index)->json.readValue(row.getString(1),OBJECT),owner,type,stock);
    }

    @Override public boolean save(String owner,Map<String,Object> row,int expected) {
        if(expected<0) return jdbc.update("""
            INSERT INTO product_conversations(id,owner_id,stock_type,stock_id,version,updated_at,data)
            VALUES(?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING
            """,row.get("id"),owner,row.get("stockType"),row.get("stockId"),row.get("version"),
            row.get("updatedAt"),json.writeValueAsString(row))==1;
        return jdbc.update("""
            UPDATE product_conversations SET version=?,updated_at=?,data=?
            WHERE owner_id=? AND id=? AND version=?
            """,row.get("version"),row.get("updatedAt"),json.writeValueAsString(row),owner,row.get("id"),expected)==1;
    }

    @Override public void delete(String owner,String id) {
        jdbc.update("DELETE FROM product_conversations WHERE owner_id=? AND id=?",owner,id);
    }
}
