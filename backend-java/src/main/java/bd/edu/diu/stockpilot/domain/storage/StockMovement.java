package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.MovementKind;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class StockMovement {
    private final String batchId;
    private final String sourceId;
    private final MovementKind kind;
    private final BigDecimal quantityKg;
    private final Instant occurredAt;
    StockMovement(String batchId, String sourceId, MovementKind kind, BigDecimal quantityKg, Instant at) {
        this.batchId = Checks.id(batchId);
        this.sourceId = Checks.id(sourceId);
        this.kind = Objects.requireNonNull(kind);
        this.quantityKg = Checks.quantity(quantityKg);
        this.occurredAt = Checks.instant(at);
    }
    public String getBatchId() { return batchId; }
    public String getSourceId() { return sourceId; }
    public MovementKind getKind() { return kind; }
    public BigDecimal getQuantityKg() { return quantityKg; }
    public Instant getOccurredAt() { return occurredAt; }
}

