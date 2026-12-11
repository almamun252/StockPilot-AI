package bd.edu.diu.stockpilot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.WebApplicationType;
import bd.edu.diu.stockpilot.bootstrap.AdministratorBootstrap;
import bd.edu.diu.stockpilot.bootstrap.AdministratorPasswordReset;
import bd.edu.diu.stockpilot.repository.UserRepository;
import java.util.Arrays;

// Framework bootstrap is separate from every existing domain class and console entry point.
@SpringBootApplication
public class StockPilotApplication {
    public static void main(String[] args) throws Exception {
        if (Arrays.asList(args).contains("--stockpilot.command=reset-demo")) { bd.edu.diu.stockpilot.infrastructure.demo.DemoResetCommand.run(args); return; }
        boolean bootstrap=Arrays.asList(args).contains("--stockpilot.command=bootstrap-admin");
        boolean ensure=Arrays.asList(args).contains("--stockpilot.command=ensure-admin");
        boolean reset=Arrays.asList(args).contains("--stockpilot.command=reset-admin");
        boolean initialize=Arrays.asList(args).contains("--stockpilot.command=initialize-db");
        SpringApplication application=new SpringApplication(StockPilotApplication.class);
        if (bootstrap || initialize || ensure || reset) { application.setWebApplicationType(WebApplicationType.NONE); }
        var context=application.run(args);
        if (bootstrap || initialize || ensure || reset) {
            try {
                if (reset) { AdministratorPasswordReset.run(context); }
                else if (ensure && context.getBean(UserRepository.class).countAdministrators() > 0) {
                    System.out.println("Administrator already exists; startup does not reset credentials.");
                }
                else if (bootstrap || ensure) { AdministratorBootstrap.run(context); }
                else { System.out.println(context.getBean(bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment.class).enabled()?"Isolated synthetic demo database ready; existing demo edits preserved.":"Development database migrations verified; no accounts seeded."); }
            } finally { context.close(); }
        }
    }
}

