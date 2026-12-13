package bd.edu.diu.stockpilot.repository;
import java.time.Instant;
import java.util.*;
public interface UserAISettingsRepository {
    Optional<Map<String,Object>> find(String owner);
    long encryptedCount();
    void masterFingerprint(String fingerprint);
    void save(String owner,String encrypted,Instant at);
    void saveModel(String owner,String mode,String model,Instant at);
    void remove(String owner,Instant at);
    void reserveTest(String id,String owner,long revision,Instant at);
    void finishTest(String id,String owner,long revision,String status,Instant at);
    long testCount(String owner,Instant since);
    long allTestCount(Instant since);
}
