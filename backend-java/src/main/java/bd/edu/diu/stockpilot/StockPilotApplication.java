package bd.edu.diu.stockpilot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.WebApplicationType;
import bd.edu.diu.stockpilot.bootstrap.AdministratorBootstrap;
import java.util.Arrays;

// Framework bootstrap is separate from every existing domain class and console entry point.
@SpringBootApplication
public class StockPilotApplication {
    public static void main(String[] args) throws java.io.IOException {
        boolean bootstrap=Arrays.asList(args).contains("--stockpilot.command=bootstrap-admin");
        boolean initialize=Arrays.asList(args).contains("--stockpilot.command=initialize-db");
        SpringApplication application=new SpringApplication(StockPilotApplication.class);
        if (bootstrap || initialize) { application.setWebApplicationType(WebApplicationType.NONE); }
        var context=application.run(args);
        if (bootstrap || initialize) {
            try {
                if (bootstrap) { AdministratorBootstrap.run(context); }
                else { System.out.println("Development database migrations verified; no accounts seeded."); }
            } finally { context.close(); }
        }
    }
}

