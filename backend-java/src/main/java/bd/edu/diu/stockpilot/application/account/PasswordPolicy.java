package bd.edu.diu.stockpilot.application.account;

import java.util.Map;

/** New-password rules are explicit; authentication never applies this minimum to existing hashes. */
public final class PasswordPolicy {
    private final int minimum;
    public PasswordPolicy(boolean localDemo) {
        this.minimum = localDemo ? 6 : 12;
    }
    public int minimumLength() { return minimum; }
    public int maximumLength() { return 128; }
    public void validate(String password) {
        if (password == null || password.isBlank() || password.length() < minimum
                || password.length() > maximumLength()) {
            throw new AccountException(AccountException.Kind.INVALID,
                    "Password must contain " + minimum + " to 128 characters");
        }
    }
    public Map<String, Integer> publicView() {
        return Map.of("minimumLength", minimum, "maximumLength", maximumLength());
    }
}
