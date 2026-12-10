package bd.edu.diu.stockpilot.domain.market;

import bd.edu.diu.stockpilot.domain.storage.StorageBatch;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;

public final class RecommendationContext {
    private final String batchId;
    private final long batchVersion;
    private final BigDecimal availableKg;
    public RecommendationContext(StorageBatch batch) {
        this.batchId = batch.getId();
        this.batchVersion = batch.getVersion();
        this.availableKg = Checks.quantity(batch.getRemainingKg());
    }
    public String getBatchId() { return batchId; }
    public long getBatchVersion() { return batchVersion; }
    public BigDecimal getAvailableKg() { return availableKg; }
}

