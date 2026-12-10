package bd.edu.diu.stockpilot.domain.market;

import bd.edu.diu.stockpilot.domain.enums.RecommendationAction;
import bd.edu.diu.stockpilot.util.Checks;

public final class AIRecommendation {
    private final RecommendationAction action;
    private final String status;
    private final String explanation;
    public AIRecommendation(RecommendationAction action, String status, String explanation) {
        if (action != RecommendationAction.INSUFFICIENT_DATA) {
            throw new IllegalArgumentException("Phase 03 local fallback cannot pretend to generate AI advice");
        }
        this.action = action;
        this.status = Checks.text(status, "Recommendation status");
        this.explanation = Checks.text(explanation, "Explanation");
    }
    public RecommendationAction getAction() { return action; }
    public String getStatus() { return status; }
    public String getExplanation() { return explanation; }
}

