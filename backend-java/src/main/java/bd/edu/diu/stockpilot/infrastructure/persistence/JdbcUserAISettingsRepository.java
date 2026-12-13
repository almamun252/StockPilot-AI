package bd.edu.diu.stockpilot.infrastructure.persistence;
import bd.edu.diu.stockpilot.repository.UserAISettingsRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Instant;
import java.util.*;
public final class JdbcUserAISettingsRepository implements UserAISettingsRepository {
    private final JdbcTemplate jdbc;
    public JdbcUserAISettingsRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Override public Optional<Map<String,Object>> find(String owner) { return jdbc.queryForList("SELECT * FROM user_ai_settings WHERE user_id=?",owner).stream().findFirst(); }
    @Override public long encryptedCount() { return jdbc.queryForObject("SELECT COUNT(*) FROM user_ai_settings WHERE encrypted_key IS NOT NULL",Long.class); }
    @Override public void masterFingerprint(String fingerprint) {
        jdbc.update("INSERT INTO credential_key_metadata(id,fingerprint) VALUES (1,?) ON CONFLICT(id) DO NOTHING",fingerprint);
        if (!fingerprint.equals(jdbc.queryForObject("SELECT fingerprint FROM credential_key_metadata WHERE id=1",String.class))) { throw new bd.edu.diu.stockpilot.infrastructure.ai.CredentialStorageException(); }
    }
    @Override public void save(String owner,String encrypted,Instant at) {
        jdbc.update("INSERT INTO user_ai_settings(user_id,encrypted_key,revision,updated_at) VALUES (?,?,1,?) ON CONFLICT(user_id) DO UPDATE SET encrypted_key=excluded.encrypted_key,revision=revision+1,updated_at=excluded.updated_at,last_success_at=NULL,last_status='NOT_TESTED'",owner,encrypted,at.toString());
    }
    @Override public void saveModel(String owner,String mode,String model,Instant at) {
        jdbc.update("""
            UPDATE user_ai_settings SET model_mode=?,model_id=?,updated_at=?,revision=revision+1,last_success_at=NULL,last_status='NOT_TESTED'
            WHERE user_id=? AND (model_mode IS NOT ? OR model_id IS NOT ?)
            """,mode,model,at.toString(),owner,mode,model);
    }
    @Override public void remove(String owner,Instant at) { jdbc.update("UPDATE user_ai_settings SET encrypted_key=NULL,revision=revision+1,updated_at=?,last_success_at=NULL,last_status='NOT_CONFIGURED' WHERE user_id=?",at.toString(),owner); }
    @Override public void reserveTest(String id,String owner,long revision,Instant at) { jdbc.update("INSERT INTO user_ai_connection_tests VALUES (?,?,?,?,'PENDING')",id,owner,revision,at.toString()); }
    @Override public void finishTest(String id,String owner,long revision,String status,Instant at) {
        jdbc.update("UPDATE user_ai_connection_tests SET status=? WHERE id=? AND status='PENDING'",status,id);
        if (status.equals("CONNECTED")) { jdbc.update("UPDATE user_ai_settings SET last_status=?,last_success_at=? WHERE user_id=? AND revision=?",status,at.toString(),owner,revision); }
        else { jdbc.update("UPDATE user_ai_settings SET last_status=? WHERE user_id=? AND revision=?",status,owner,revision); }
    }
    @Override public long testCount(String owner,Instant since) { return jdbc.queryForObject("SELECT COUNT(*) FROM user_ai_connection_tests WHERE user_id=? AND requested_at>=?",Long.class,owner,since.toString()); }
    @Override public long allTestCount(Instant since) { return jdbc.queryForObject("SELECT COUNT(*) FROM user_ai_connection_tests WHERE requested_at>=?",Long.class,since.toString()); }
}
