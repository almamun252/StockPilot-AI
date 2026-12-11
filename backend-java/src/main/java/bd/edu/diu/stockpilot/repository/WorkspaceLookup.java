package bd.edu.diu.stockpilot.repository;

import java.util.List;
import java.util.Map;

/** Interface abstraction separates authorized name lookup from its JDBC implementation. */
public interface WorkspaceLookup {
    List<Map<String, Object>> find(String actor, String role, String kind, String query, int page, int size);
}
