package bd.edu.diu.stockpilot.domain.port;

import bd.edu.diu.stockpilot.domain.market.*;

public interface AIProvider {
    AIRecommendation recommend(RecommendationContext context);
}

