package bd.edu.diu.stockpilot.repository;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import java.time.*;
import java.util.*;
public interface MarketRepository {
    Map<String,Object> market(String id);
    List<Map<String,Object>> markets(String district,int page,int size);
    void saveMarket(String id,String name,String location,String district,String actor,Instant at);
    Map<String,Object> observation(String id);
    List<Map<String,Object>> observations(String product,String market,String type,DataProvenance provenance,LocalDate from,LocalDate to,boolean retracted,int page,int size);
    List<Map<String,Object>> series(String product,String market,String type,DataProvenance provenance,LocalDate from,LocalDate to);
    boolean duplicate(String product,String market,String type,DataProvenance provenance,LocalDate date);
    void saveObservation(String id,MarketPriceRecord row,String type,String source,String reference,boolean verified,String actor,Instant at);
    void retract(String id,String reason,String actor,Instant at);
    void saveImport(String id,String actor,Instant at,String sha,int accepted,List<Map<String,Object>> errors);
    Map<String,Object> importResult(String id);
    void saveForecast(String id,Map<String,Object> data,List<String> inputs);
    Map<String,Object> forecast(String id);
    List<Map<String,Object>> forecasts(String product,String market,String type,DataProvenance provenance,int page,int size);
    List<Map<String,Object>> forecastInputs(String id);
}
