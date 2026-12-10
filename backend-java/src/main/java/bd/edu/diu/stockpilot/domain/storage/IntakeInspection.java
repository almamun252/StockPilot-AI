package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.ProductCondition;
import bd.edu.diu.stockpilot.util.Checks;
import java.time.Instant;
import java.util.Objects;

public final class IntakeInspection {
    private final String inspectorId;
    private final ProductCondition condition;
    private final boolean accepted;
    private final Instant inspectedAt;
    private final String notes;
    IntakeInspection(String inspectorId, ProductCondition condition, boolean accepted, Instant inspectedAt, String notes) {
        this.inspectorId = Checks.id(inspectorId);
        this.condition = Objects.requireNonNull(condition);
        this.accepted = accepted;
        this.inspectedAt = Checks.instant(inspectedAt);
        this.notes = Checks.text(notes, "Inspection notes");
    }
    public String getInspectorId() { return inspectorId; }
    public ProductCondition getCondition() { return condition; }
    public boolean isAccepted() { return accepted; }
    public Instant getInspectedAt() { return inspectedAt; }
    public String getNotes() { return notes; }
}

