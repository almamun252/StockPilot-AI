package bd.edu.diu.stockpilot.repository;
import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.application.inventory.InventoryData.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogPage;
import bd.edu.diu.stockpilot.domain.storage.StorageBatch;
import bd.edu.diu.stockpilot.domain.enums.RequestStatus;
import java.time.Instant;
import java.util.*;
public interface InventoryRepository {
    void complete(String actorId,String operation,String key,String hash,String result,Instant at);
    Request request(String id);
    Inspection inspection(String id);
    Optional<Inspection> latestInspection(String requestId);
    Batch batch(String id);
    Batch deposit(String id);
    void insertRequest(Request request);
    void insertInspection(Inspection inspection);
    void transition(Request request,RequestStatus state,String actorId,String reason,String inspectionId,Instant at);
    void insertBatch(StorageBatch batch,String inspectionId);
    CatalogPage<Request> requests(String actorId,boolean customer,InventoryFilter filter);
    CatalogPage<Batch> batches(String actorId,boolean customer,InventoryFilter filter);
    List<Map<String,Object>> inspections(String requestId);
    List<Map<String,Object>> events(String requestId);
    CatalogPage<Map<String,Object>> movements(String actorId,boolean customer,InventoryFilter filter);
    Map<String,Object> movement(String id);
    List<Map<String,Object>> summaries(String actorId,boolean customer,InventoryFilter filter,String group);
}
