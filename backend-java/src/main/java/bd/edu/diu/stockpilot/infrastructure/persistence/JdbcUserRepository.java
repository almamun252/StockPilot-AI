package bd.edu.diu.stockpilot.infrastructure.persistence;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

public final class JdbcUserRepository implements UserRepository {
    private static final String SELECT = "SELECT u.*, c.phone, c.address FROM users u LEFT JOIN customer_profiles c ON c.user_id=u.id";
    private final JdbcTemplate jdbc;
    private final UserFactory factory;
    public JdbcUserRepository(JdbcTemplate jdbc, UserFactory factory) { this.jdbc = jdbc; this.factory = factory; }

    private StoredAccount mapAccount(ResultSet row, int index) throws SQLException {
        Role role = Role.valueOf(row.getString("role"));
        User user = factory.create(row.getString("id"), row.getString("email"), row.getString("display_name"), role,
                AccountStatus.valueOf(row.getString("status")), row.getString("phone"), row.getString("address"));
        return new StoredAccount(user, row.getString("password_hash"), row.getLong("authentication_version"),
                Instant.parse(row.getString("created_at")));
    }
    @Override public Optional<StoredAccount> findById(String id) {
        List<StoredAccount> rows = jdbc.query(SELECT + " WHERE u.id=?", this::mapAccount, id);
        return rows.stream().findFirst();
    }
    @Override public Optional<StoredAccount> findByEmail(String email) {
        List<StoredAccount> rows = jdbc.query(SELECT + " WHERE u.email=? COLLATE NOCASE", this::mapAccount, email);
        return rows.stream().findFirst();
    }
    @Override public void insert(User user, String hash, Instant at) {
        jdbc.update("INSERT INTO users(id,email,display_name,password_hash,role,status,created_at) VALUES (?,?,?,?,?,?,?)",
                user.getId(), user.getEmail(), user.getDisplayName(), hash, user.getRole().name(), user.getStatus().name(), at.toString());
        if (user instanceof Customer customer) {
            jdbc.update("INSERT INTO customer_profiles(user_id,phone,address) VALUES (?,?,?)",
                    user.getId(), customer.getPhone(), customer.getAddress());
        }
    }
    @Override public void updateProfile(User user) {
        jdbc.update("UPDATE users SET display_name=? WHERE id=?", user.getDisplayName(), user.getId());
        if (user instanceof Customer customer) {
            jdbc.update("UPDATE customer_profiles SET phone=?,address=? WHERE user_id=?", customer.getPhone(), customer.getAddress(), user.getId());
        }
    }
    @Override public void updateStatus(String id, AccountStatus status) {
        jdbc.update("UPDATE users SET status=?,authentication_version=authentication_version+1 WHERE id=?", status.name(), id);
    }
    @Override public boolean updatePassword(String id, String hash, long expectedVersion) {
        return jdbc.update("UPDATE users SET password_hash=?,authentication_version=authentication_version+1 WHERE id=? AND authentication_version=?",
                hash, id, expectedVersion) == 1;
    }
    @Override public long countAdministrators() {
        return Objects.requireNonNull(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role='SYSTEM_ADMIN'", Long.class));
    }
    @Override public UserPage search(Role role, AccountStatus status, String query, int page, int size, String sort) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> parameters = new ArrayList<>();
        if (role != null) { where.append(" AND u.role=?"); parameters.add(role.name()); }
        if (status != null) { where.append(" AND u.status=?"); parameters.add(status.name()); }
        if (query != null && !query.isBlank()) {
            where.append(" AND (instr(lower(u.email),lower(?))>0 OR instr(lower(u.display_name),lower(?))>0)");
            parameters.add(query); parameters.add(query);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM users u" + where, Long.class, parameters.toArray());
        String order = "email".equals(sort) ? "u.email ASC,u.id ASC" : "u.created_at DESC,u.id ASC";
        parameters.add(size); parameters.add(Math.multiplyExact(page, size));
        List<StoredAccount> rows = jdbc.query(SELECT + where + " ORDER BY " + order + " LIMIT ? OFFSET ?", this::mapAccount, parameters.toArray());
        List<User> users = new ArrayList<>();
        for (StoredAccount row : rows) { users.add(row.getUser()); }
        return new UserPage(users, page, size, Objects.requireNonNull(total));
    }
    @Override public void audit(String actorId, String operation, String targetId, Instant at) {
        jdbc.update("INSERT INTO audit_events(id,actor_id,operation,entity_type,entity_id,occurred_at,correlation_id,summary) VALUES (?,?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(), actorId, operation, "USER", targetId, at.toString(),
                UUID.randomUUID().toString(), "Account operation completed");
    }
    @Override public Optional<MutationReceipt> findReceipt(String actorId, String operation, String key) {
        List<MutationReceipt> rows = jdbc.query("SELECT request_hash,result_id FROM idempotency_requests WHERE actor_id=? AND operation=? AND request_key=?",
                (row, index) -> new MutationReceipt(row.getString(1), row.getString(2)), actorId, operation, key);
        return rows.stream().findFirst();
    }
    @Override public void saveReceipt(String actorId, String operation, String key, String hash, String resultId, Instant at) {
        jdbc.update("INSERT INTO idempotency_requests(id,actor_id,operation,request_key,request_hash,result_type,result_id,created_at) VALUES (?,?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(), actorId, operation, key, hash, "USER", resultId, at.toString());
    }
}

