package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

public final class QualityInspection {
    private final String batchId;
    private final String inspectorId;
    private final ProductCondition condition;
    private final BigDecimal temperatureCelsius;
    private final int remainingShelfDays;
    private final Instant inspectedAt;
    private final String notes;

    public QualityInspection(StorageBatch batch, User inspector, ProductCondition condition,
                             BigDecimal temperature, int remainingShelfDays, Instant at, String notes) {
        Objects.requireNonNull(batch);
        batch.getWarehouse().requireAssigned(inspector, Operation.INSPECT);
        this.batchId = batch.getId();
        this.inspectorId = inspector.getId();
        this.condition = Objects.requireNonNull(condition);
        this.temperatureCelsius = Objects.requireNonNull(temperature).setScale(2, RoundingMode.UNNECESSARY);
        this.inspectedAt = Checks.instant(at);
        this.notes = Checks.text(notes, "Quality notes");
        if (remainingShelfDays < 0 || at.isBefore(batch.getDeposit().getDepositedAt())) {
            throw new IllegalArgumentException("Quality shelf life/time is invalid");
        }
        this.remainingShelfDays = remainingShelfDays;
    }
    public String getBatchId() { return batchId; }
    public String getInspectorId() { return inspectorId; }
    public ProductCondition getCondition() { return condition; }
    public BigDecimal getTemperatureCelsius() { return temperatureCelsius; }
    public int getRemainingShelfDays() { return remainingShelfDays; }
    public Instant getInspectedAt() { return inspectedAt; }
    public String getNotes() { return notes; }
}

