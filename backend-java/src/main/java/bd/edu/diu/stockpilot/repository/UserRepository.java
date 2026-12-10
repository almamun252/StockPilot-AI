package bd.edu.diu.stockpilot.repository;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.User;
import java.time.Instant;
import java.util.Optional;

// A focused contract keeps SQL and security storage out of the academic User hierarchy.
public interface UserRepository {
    Optional<StoredAccount> findById(String id);
    Optional<StoredAccount> findByEmail(String email);
    void insert(User user, String passwordHash, Instant createdAt);
    void updateProfile(User user);
    void updateStatus(String id, AccountStatus status);
    boolean updatePassword(String id, String hash, long expectedAuthenticationVersion);
    long countAdministrators();
    UserPage search(Role role, AccountStatus status, String query, int page, int size, String sort);
    void audit(String actorId, String operation, String targetId, Instant at);
    Optional<MutationReceipt> findReceipt(String actorId, String operation, String key);
    void saveReceipt(String actorId, String operation, String key, String hash, String resultId, Instant at);
}

