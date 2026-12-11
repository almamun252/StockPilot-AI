package bd.edu.diu.stockpilot.infrastructure.demo;
import bd.edu.diu.stockpilot.StockPilotApplication;
import org.springframework.boot.*;
import org.springframework.core.env.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Build a complete replacement first. A failed seed never removes the original demo database. */
public final class DemoResetCommand {
    private DemoResetCommand(){}
    public static void run(String[] arguments) throws Exception {
        Map<String,Object> values=new HashMap<>();for(String argument:arguments){if(argument.startsWith("--") && argument.contains("=")){int split=argument.indexOf('=');values.put(argument.substring(2,split),argument.substring(split+1));}}
        StandardEnvironment env=new StandardEnvironment();env.getPropertySources().addFirst(new MapPropertySource("demo-command",values));env.setActiveProfiles(env.getProperty("spring.profiles.active","").split(","));
        DemoEnvironment demo=new DemoEnvironment(env);
        if(!demo.enabled() || !env.getProperty("stockpilot.demo.reset-confirmed",Boolean.class,false)){throw new IllegalStateException("Explicit local demo mode and reset confirmation are required");}
        Path original=demo.database();if(!Files.isRegularFile(original)){throw new IllegalStateException("Existing demo database is required for reset");}
        try(var lease=DemoDatabaseLease.acquire(demo)){
            try(Connection connection=DriverManager.getConnection("jdbc:sqlite:"+original);Statement statement=connection.createStatement();ResultSet marker=statement.executeQuery("SELECT version FROM demo_seed WHERE id=1")){if(!marker.next() || marker.getInt(1)!=1){throw new IllegalStateException("Not a recognized demo database");}}
            Path staged=original.resolveSibling("stockpilot-demo-rebuild-"+UUID.randomUUID()+".sqlite3");
            List<String> next=new ArrayList<>();for(String argument:arguments){if(!argument.startsWith("--stockpilot.database.path=")){next.add(argument);}}next.add("--stockpilot.database.path="+staged);
            DemoDatabaseLease.rebuilding(true);
            try{
                SpringApplication app=new SpringApplication(StockPilotApplication.class);app.setWebApplicationType(WebApplicationType.NONE);
                try(var context=app.run(next.toArray(String[]::new))){context.getBean(DemoDataInitializer.class).status();}
            } finally {DemoDatabaseLease.rebuilding(false);}
            // Flush a stopped database's WAL before retaining its coherent recovery copy.
            try(Connection connection=DriverManager.getConnection("jdbc:sqlite:"+original);Statement statement=connection.createStatement();ResultSet result=statement.executeQuery("PRAGMA wal_checkpoint(TRUNCATE)")){if(!result.next() || result.getInt(1)!=0){throw new IllegalStateException("Demo database is busy; reset was refused");}}
            Path backup=original.resolveSibling("stockpilot-demo-backup-"+UUID.randomUUID()+".sqlite3");
            Files.move(original,backup,StandardCopyOption.ATOMIC_MOVE);
            try{Files.move(staged,original,StandardCopyOption.ATOMIC_MOVE);}catch(Exception failure){Files.move(backup,original,StandardCopyOption.ATOMIC_MOVE);throw failure;}
            System.out.println("Demo reset complete. Previous demo database retained at "+backup+". Active demo changes and personal AI settings were replaced; external master keys were not touched.");
        }
    }
}
