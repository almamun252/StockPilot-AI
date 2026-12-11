package bd.edu.diu.stockpilot.bootstrap;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.exception.StockPilotException;
import org.springframework.context.ConfigurableApplicationContext;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class AdministratorBootstrap {
    private AdministratorBootstrap() { }
    public static void run(ConfigurableApplicationContext context) throws IOException {
        Console console = System.console();
        if (console == null && !context.getEnvironment().getProperty("stockpilot.bootstrap.stdin", Boolean.class, false)) {
            throw new IllegalStateException("Use an interactive terminal or the explicit secure-input bootstrap script");
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        PasswordPolicy policy = context.getBean(PasswordPolicy.class);
        while (true) {
            char[] password = null;
            char[] confirmation = null;
            try {
                String email = console == null ? reader.readLine() : console.readLine("Administrator email: ");
                String name = console == null ? reader.readLine() : console.readLine("Display name: ");
                if (email == null || name == null) { throw new IOException("Administrator setup cancelled; no account created"); }
                if (console == null) {
                    String value = reader.readLine();
                    if (value == null) { throw new IOException("Administrator setup cancelled; no account created"); }
                    password = value.toCharArray();
                } else {
                    password = console.readPassword("New password (%d-128 characters): ", policy.minimumLength());
                    confirmation = console.readPassword("Confirm new password: ");
                    if (password == null || confirmation == null) { throw new IOException("Administrator setup cancelled"); }
                    if (!Arrays.equals(password, confirmation)) {
                        System.out.println("Passwords do not match. Please try again.");
                        continue;
                    }
                }
                context.getBean(AccountService.class).bootstrapAdministrator(email, new String(password), name);
                System.out.println("Administrator created. No password was logged. Existing accounts were preserved.");
                return;
            } catch (StockPilotException | IllegalArgumentException error) {
                if (error instanceof AccountException account && account.getKind() != AccountException.Kind.INVALID) { throw error; }
                // Do not echo invalid input: it may contain credentials.
                System.out.printf("Invalid setup input. Check email/display name and use a %d-128 character password. Try again.%n", policy.minimumLength());
            } finally {
                if (password != null) { Arrays.fill(password, '\0'); }
                if (confirmation != null) { Arrays.fill(confirmation, '\0'); }
            }
        }
    }
}
