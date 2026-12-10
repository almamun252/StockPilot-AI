package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.domain.user.User;
import java.time.Instant;
import java.util.Objects;

/** Internal persistence/security value. Never returned by a controller. */
public final class StoredAccount {
    private final User user;
    private final String passwordHash;
    private final long authenticationVersion;
    private final Instant createdAt;
    public StoredAccount(User user, String passwordHash, long authenticationVersion, Instant createdAt) {
        this.user = Objects.requireNonNull(user);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.authenticationVersion = authenticationVersion;
        this.createdAt = Objects.requireNonNull(createdAt);
    }
    public User getUser() { return user; }
    public String getPasswordHash() { return passwordHash; }
    public long getAuthenticationVersion() { return authenticationVersion; }
    public Instant getCreatedAt() { return createdAt; }
}

