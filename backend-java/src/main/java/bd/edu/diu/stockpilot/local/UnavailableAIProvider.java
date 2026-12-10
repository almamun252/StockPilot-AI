package bd.edu.diu.stockpilot.local;

import bd.edu.diu.stockpilot.domain.enums.RecommendationAction;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.port.AIProvider;
import java.util.Objects;

// Realization: a safe local implementation, explicitly not a Gemini/LLM adapter.
public final class UnavailableAIProvider implements AIProvider {
    @Override
    public AIRecommendation recommend(RecommendationContext context) {
        Objects.requireNonNull(context);
        return new AIRecommendation(RecommendationAction.INSUFFICIENT_DATA, "PROVIDER_UNAVAILABLE",
                "External AI is disabled in Phase 03; no live prices or AI recommendation were generated.");
    }
}

