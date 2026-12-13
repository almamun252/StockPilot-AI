package bd.edu.diu.stockpilot.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public interface BookingLedger {
  Map<String, Object> plan(String id);

  void save(String id, String source, long committed, String phase, Map<String, Object> details);

  void event(String id, String actor, String action, Instant at, Map<String, Object> details);

  List<Map<String, Object>> history(String id);

  List<String> activeForOwner(String owner);

  long committedGrams(String stock, String excluding);

  record TransferAllocation(BigDecimal cost, boolean complete) {}

  TransferAllocation transferCost(
      String request,
      String source,
      String owner,
      String product,
      String actor,
      BigDecimal moved,
      Instant at);
}
