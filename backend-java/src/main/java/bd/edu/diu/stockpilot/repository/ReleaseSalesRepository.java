package bd.edu.diu.stockpilot.repository;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.domain.enums.WithdrawalStatus;
import java.time.Instant;
import java.util.*;
public interface ReleaseSalesRepository {
    Map<String,Object> withdrawal(String id);
    Map<String,Object> release(String id);
    Map<String,Object> intent(String id);
    Optional<Map<String,Object>> pendingIntent(String withdrawal);
    List<Map<String,Object>> releases(String batch);
    List<Map<String,Object>> salesForRelease(String release);
    Map<String,Object> sale(String id);
    void saveWithdrawal(WithdrawalRequest request,String actor,Instant at);
    void transition(String id,String oldStatus,WithdrawalStatus status,String actor,String reason,Instant at);
    void saveIntent(SaleIntent intent,String owner,String buyer);
    void cancelIntent(String id);
    void saveRelease(StockRelease release,long versionBefore);
    void saveSale(SalesTransaction sale,String actor,String buyer);
    List<Map<String,Object>> list(String kind,String actor,boolean owner,String warehouse,String batch,String status,int page,int size);
    Map<String,Object> totals(String actor,boolean owner,String warehouse);
    java.math.BigDecimal unallocatedFees(String owner,String warehouse);
    java.math.BigDecimal scopedFees(String actor,boolean owner,String warehouse);
    List<Map<String,Object>> history(String withdrawal);
    List<Map<String,Object>> customerInvoices(String owner,String warehouse);
}
