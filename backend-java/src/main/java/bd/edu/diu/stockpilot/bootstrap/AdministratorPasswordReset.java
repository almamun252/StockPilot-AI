package bd.edu.diu.stockpilot.bootstrap;

import bd.edu.diu.stockpilot.application.account.*;
import org.springframework.context.ConfigurableApplicationContext;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Hidden console input or the explicit local secure-stdin script; never HTTP or command-line passwords. */
public final class AdministratorPasswordReset {
    private AdministratorPasswordReset() { }
    public static void run(ConfigurableApplicationContext context) throws IOException {
        Console console = System.console();
        char[] password = null;
        char[] confirmation = null;
        try {
            String email;
            if (console != null) {
                email = console.readLine("Administrator email: ");
                password = console.readPassword("New password (%d-128 characters): ", context.getBean(PasswordPolicy.class).minimumLength());
                confirmation = console.readPassword("Confirm new password: ");
            } else {
                if (!context.getEnvironment().getProperty("stockpilot.recovery.stdin", Boolean.class, false)) {
                    throw new IllegalStateException("Use an interactive console or Reset-AdminPassword.ps1");
                }
                BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
                email = reader.readLine();
                String value = reader.readLine();
                String repeated = reader.readLine();
                if (value != null) { password = value.toCharArray(); }
                if (repeated != null) { confirmation = repeated.toCharArray(); }
            }
            if (email == null || password == null || confirmation == null) { throw new IOException("Password reset cancelled"); }
            if (!Arrays.equals(password, confirmation)) { throw new AccountException(AccountException.Kind.INVALID, "Passwords do not match; nothing was reset"); }
            context.getBean(LocalAdministratorRecovery.class).reset(email, new String(password));
            System.out.println("SUCCESS: selected administrator password reset; prior sessions revoked. Account status and other records were preserved.");
        } finally {
            if (password != null) { Arrays.fill(password, '\0'); }
            if (confirmation != null) { Arrays.fill(confirmation, '\0'); }
        }
    }
}
