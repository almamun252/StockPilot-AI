package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.domain.enums.Role;
import bd.edu.diu.stockpilot.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;

/** An explicit local maintenance capability; deliberately has no HTTP controller. */
public final class LocalAdministratorRecovery {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final PasswordPolicy policy;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final boolean enabled;

    public LocalAdministratorRecovery(UserRepository users, PasswordEncoder passwords,
            PasswordPolicy policy, TransactionTemplate transactions, Clock clock, boolean enabled) {
        this.users = users;
        this.passwords = passwords;
        this.policy = policy;
        this.transactions = transactions;
        this.clock = clock;
        this.enabled = enabled;
    }

    public void reset(String email, String password) {
        if (!enabled) {
            throw new AccountException(AccountException.Kind.FORBIDDEN,
                    "Local administrator recovery is disabled");
        }
        policy.validate(password);
        String normalizedEmail = AccountService.normalizeEmail(email);
        // Hash outside the write transaction; the selected account is checked again atomically.
        String hash = passwords.encode(password);
        transactions.executeWithoutResult(transaction -> {
            StoredAccount selected = users.findByEmail(normalizedEmail).orElseThrow(() ->
                    new AccountException(AccountException.Kind.NOT_FOUND,
                            "Account not found. Use initial administrator setup if no administrator exists."));
            if (selected.getUser().getRole() != Role.SYSTEM_ADMIN) {
                throw new AccountException(AccountException.Kind.FORBIDDEN,
                        "Selected account is not an administrator");
            }
            String id = selected.getUser().getId();
            if (!users.updatePassword(id, hash, selected.getAuthenticationVersion())) {
                throw new AccountException(AccountException.Kind.CONFLICT,
                        "Account changed; retry the local recovery operation");
            }
            // The existing authentication-version check revokes this account's old sessions.
            users.audit(id, "LOCAL_ADMIN_PASSWORD_RESET", id, clock.instant());
        });
    }
}
