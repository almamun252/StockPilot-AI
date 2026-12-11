package bd.edu.diu.stockpilot.infrastructure.demo;
import org.springframework.core.env.Environment;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import java.nio.file.*;

/** Fail closed before opening SQLite: demo identity belongs to one explicitly selected local file. */
public final class DemoEnvironment {
    private final boolean enabled;
    private final Path canonical;
    public DemoEnvironment(Environment env) {
        enabled=env.getProperty("stockpilot.demo.enabled",Boolean.class,false);
        if(!enabled){canonical=null;return;}
        if(!env.matchesProfiles("demo") || env.matchesProfiles("prod","production") ||
                !java.util.Set.of("127.0.0.1","::1","localhost").contains(env.getProperty("server.address","127.0.0.1"))) {
            throw new IllegalStateException("Demo mode requires explicit local demo profile, never production");
        }
        Path root=Path.of(env.getRequiredProperty("stockpilot.demo.project-root")).toAbsolutePath().normalize();
        if(!Files.isRegularFile(root.resolve("AGENTS.md")) || !Files.isRegularFile(root.resolve("backend-java/pom.xml"))) {
            throw new IllegalStateException("Demo project root is invalid");
        }
        canonical=root.resolve("database/demo/stockpilot-demo.sqlite3");
        Path selected=Path.of(env.getRequiredProperty("stockpilot.database.path")).toAbsolutePath().normalize();
        boolean staging=DemoDatabaseLease.rebuilding() && selected.getParent().equals(canonical.getParent()) &&
                selected.getFileName().toString().matches("stockpilot-demo-rebuild-[a-f0-9-]{36}\\.sqlite3");
        if(!selected.equals(canonical) && !staging){throw new IllegalStateException("Demo database must be the isolated database/demo/stockpilot-demo.sqlite3");}
        try {for(Path p=selected;p!=null;p=p.getParent()){if(Files.isSymbolicLink(p) || Files.exists(p) && !p.toRealPath().equals(p)){throw new IllegalStateException("Demo paths must not contain links or redirected directories");}}} catch(java.io.IOException error){throw new IllegalStateException("Cannot verify demo path",error);}
    }
    public boolean enabled(){return enabled;}
    public Path database(){if(!enabled){throw new IllegalStateException("Demo mode is disabled");}return canonical;}
    public DataProvenance provenance(){return enabled?DataProvenance.SIMULATED:DataProvenance.ACTUAL;}
}
