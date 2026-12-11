package bd.edu.diu.stockpilot.advisor;
import bd.edu.diu.stockpilot.domain.port.AIProvider;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.enums.RecommendationAction;
/** Extends the historical minimal contract without modifying protected academic source. */
public interface AdvisorProvider extends AIProvider {
    AdvisorDecision recommend(AdvisorContext context,String language);
    @Override default AIRecommendation recommend(RecommendationContext context) {
        java.util.Objects.requireNonNull(context);
        return new AIRecommendation(RecommendationAction.INSUFFICIENT_DATA,"RICH_CONTEXT_REQUIRED","Validated market, cost and quality context is required for external advice.");
    }
}
