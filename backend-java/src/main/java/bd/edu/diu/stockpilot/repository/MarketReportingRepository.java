package bd.edu.diu.stockpilot.repository;

import java.util.*;
import java.util.function.Supplier;

/** A persistence port shared by Spring/JDBC and standalone Android SQLite. */
public interface MarketReportingRepository {
  <T> T transaction(Supplier<T> operation);

  Map<String, Object> user(String id);

  List<Map<String, Object>> catalog(String kind);

  void localize(String kind, String id, Map<String, Object> names);

  List<Map<String, Object>> assignments(String representative);

  boolean assigned(String representative, String market);

  void assign(String representative, String market, String actor, boolean active, String at);

  List<Map<String, Object>> reportPage(String representative, int page);

  List<Map<String, Object>> coverage(String day);

  List<Map<String, Object>> reports(String representative);

  Map<String, Object> dailyCounts(String representative, String day);

  Map<String,Object> marketMetrics(String day);

  Map<String, Object> reportForObservation(String observation);

  Map<String, Object> report(String id);

  void saveReport(Map<String, Object> report, boolean create);

  Map<String, Object> observation(String id);

  Map<String, Object> effective(
      String product, String market, String type, String date, String provenance);

  Map<String, Object> latest(
      String product, String market, String type, String date, String provenance);

  Map<String, Object> previous(String product, String market, String type, String date);

  void activate(Map<String, Object> report, String actor, String at);

  void retract(String observation, String actor, String at, String reason);

  void event(String record, String actor, String action, String at, Map<String, Object> details);

  List<Map<String, Object>> events(String record);

  Map<String, Object> receipt(String actor, String key);

  void receipt(String actor, String key, String fingerprint, Map<String, Object> result);
}
