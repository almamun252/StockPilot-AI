package bd.edu.diu.stockpilot.advisor;
import bd.edu.diu.stockpilot.domain.enums.RecommendationAction;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
public final class AdvisorDecision {
    private final RecommendationAction action;
    private final String scenarioId;
    private final LocalDate reviewOn;
    private final BigDecimal partialKg;
    private final List<String> reasons;
    public AdvisorDecision(RecommendationAction action,String scenarioId,LocalDate reviewOn,BigDecimal partialKg,List<String> reasons) {
        this.action=Objects.requireNonNull(action); this.scenarioId=Objects.requireNonNull(scenarioId); this.reviewOn=Objects.requireNonNull(reviewOn); this.partialKg=Objects.requireNonNull(partialKg); this.reasons=List.copyOf(reasons);
    }
    public RecommendationAction getAction() { return action; }
    public String getScenarioId() { return scenarioId; }
    public LocalDate getReviewOn() { return reviewOn; }
    public BigDecimal getPartialKg() { return partialKg; }
    public List<String> getReasons() { return reasons; }
}
