package bd.edu.diu.stockpilot.advisor;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDate;
/** An allowlisted, identity-free provider snapshot; financial facts originate in Java. */
public final class AdvisorContext {
    private final Map<String,Object> facts;
    private final Set<String> reasons;
    private final Set<String> scenarios;
    private final BigDecimal availableKg;
    private final LocalDate today;
    private final boolean sufficient;
    public AdvisorContext(Map<String,Object> facts,Set<String> reasons,Set<String> scenarios,BigDecimal availableKg,LocalDate today,boolean sufficient) {
        this.facts=Collections.unmodifiableMap(new LinkedHashMap<>(facts)); this.reasons=Set.copyOf(reasons); this.scenarios=Set.copyOf(scenarios); this.availableKg=availableKg; this.today=today; this.sufficient=sufficient;
    }
    public Map<String,Object> getFacts() { return facts; }
    public Set<String> getReasons() { return reasons; }
    public Set<String> getScenarios() { return scenarios; }
    public BigDecimal getAvailableKg() { return availableKg; }
    public LocalDate getToday() { return today; }
    public boolean isSufficient() { return sufficient; }
}
