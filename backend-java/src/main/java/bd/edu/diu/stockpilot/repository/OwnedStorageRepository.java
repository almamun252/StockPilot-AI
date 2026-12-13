package bd.edu.diu.stockpilot.repository;
import java.util.*;
/** Persistence port: the application owns authorization and domain decisions. */
public interface OwnedStorageRepository {
    Map<String,Object> location(String id);
    List<Map<String,Object>> locations(String owner);
    void saveLocation(Map<String,Object> values, boolean create);
    Map<String,Object> stock(String id);
    Map<String,Object> stockFinancials(String id);
    Map<String,Object> productSummary(String owner);
    List<Map<String,Object>> stocks(String owner, int page);
    long locationOccupancy(String id);
    void insertStock(Map<String,Object> values);
    void updateStock(String id,long remaining,long cost,boolean complete);
    List<Map<String,Object>> history(String stock,String kind);
    List<Map<String,Object>> ledgerHistory(String stock,String kind);
    void append(String kind,Map<String,Object> values);
    List<Map<String,Object>> warehouses(String owner);
    List<Map<String,Object>> assignedWarehouses(String operator);
    boolean owns(String owner,String warehouse);
    void grant(String warehouse,String owner,String admin,String at);
    Map<String,Object> warehouseSummary(String warehouse);
    List<Map<String,Object>> warehouseExpenses(String warehouse);
    Map<String,Object> projection(String id);
    Map<String,Object> latestProjection(String stock);
    Map<String,Object> job(String id);
    List<Map<String,Object>> jobs(String actor,String type,String subject);
    Map<String,Object> cachedJob(String actor,String fingerprint,String now);
    long hourlyJobs(String actor,String since);
    void abandonJobs(String now);
    void finishJob(String id,String status,String result,String expiresAt);
    List<Map<String,Object>> notifications(String owner);
}
