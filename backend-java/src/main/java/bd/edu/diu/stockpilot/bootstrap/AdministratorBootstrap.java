package bd.edu.diu.stockpilot.bootstrap;

import bd.edu.diu.stockpilot.application.account.AccountService;
import org.springframework.context.ConfigurableApplicationContext;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class AdministratorBootstrap {
    private AdministratorBootstrap() { }
    public static void run(ConfigurableApplicationContext context) throws IOException {
        String email;
        String name;
        char[] password;
        Console console=System.console();
        if (console!=null) {
            email=console.readLine("Administrator email: ");
            name=console.readLine("Display name: ");
            password=console.readPassword("Password (12-128 characters): ");
        } else {
            if (!context.getEnvironment().getProperty("stockpilot.bootstrap.stdin",Boolean.class,false)) {
                throw new IllegalStateException("Use an interactive terminal or the explicit secure-input bootstrap script");
            }
            BufferedReader reader=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
            email=reader.readLine(); name=reader.readLine();
            String value=reader.readLine();
            if (value==null) { throw new IllegalArgumentException("Bootstrap input missing"); }
            password=value.toCharArray();
        }
        if (password==null) { throw new IllegalArgumentException("Bootstrap password missing"); }
        try {
            context.getBean(AccountService.class).bootstrapAdministrator(email,new String(password),name);
            System.out.println("Administrator created. No password was logged. Bootstrap will refuse a second administrator.");
        } finally { Arrays.fill(password,'\0'); }
    }
}

