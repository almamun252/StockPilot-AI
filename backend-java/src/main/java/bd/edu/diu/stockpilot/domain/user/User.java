package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.util.Locale;
import java.util.Objects;

// Generalization: every user shares validated identity, not password persistence.
public abstract class User {
    private final String id;
    private final String email;
    private String displayName;
    private AccountStatus status;

    protected User(String id, String email, String displayName, AccountStatus status) {
        this.id = Checks.id(id);
        this.email = Checks.text(email, "Email").toLowerCase(Locale.ROOT);
        if (!this.email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new IllegalArgumentException("Email must have a valid address structure");
        }
        this.displayName = validatedName(displayName);
        this.status = Objects.requireNonNull(status, "Account status");
    }

    public abstract Role getRole();
    public abstract boolean canPerform(Operation operation);

    protected boolean isActive() { return status == AccountStatus.ACTIVE; }
    private static String validatedName(String name) {
        String result = Checks.text(name, "Display name");
        if (result.length() > 120) { throw new IllegalArgumentException("Display name must not exceed 120 characters"); }
        return result;
    }
    public void changeDisplayName(String name) { this.displayName = validatedName(name); }
    public void changeStatus(AccountStatus status) { this.status = Objects.requireNonNull(status); }
    public String getId() { return id; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public AccountStatus getStatus() { return status; }
}

