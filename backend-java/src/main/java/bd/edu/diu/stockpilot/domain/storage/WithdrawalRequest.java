package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class WithdrawalRequest {
    private final String id;
    private final StorageBatch batch;
    private final BigDecimal quantityKg;
    private final Instant requestedAt;
    private WithdrawalStatus status = WithdrawalStatus.SUBMITTED;
    private Instant approvedAt;
    public WithdrawalRequest(String id, StorageBatch batch, Customer owner, BigDecimal quantityKg, Instant at) {
        this.id = Checks.id(id);
        this.batch = Objects.requireNonNull(batch);
        this.quantityKg = Checks.quantity(quantityKg);
        this.requestedAt = Checks.instant(at);
        if (!batch.getOwner().getId().equals(owner.getId()) || !owner.canPerform(Operation.REQUEST_WITHDRAWAL)
                || at.isBefore(batch.getDeposit().getDepositedAt())) {
            throw new InvalidTransactionException("Withdrawal requires the active product owner and valid time");
        }
    }
    public void approve(WarehouseManager manager, Instant at) {
        batch.getWarehouse().requireAssigned(manager, Operation.APPROVE);
        requireSubmitted();
        at = Checks.instant(at);
        if (at.isBefore(requestedAt)) { throw new InvalidTransactionException("Approval predates withdrawal request"); }
        approvedAt = at;
        status = WithdrawalStatus.APPROVED;
    }
    public void cancel(Customer owner) {
        if (!batch.getOwner().getId().equals(owner.getId()) || status == WithdrawalStatus.EXECUTED
                || status == WithdrawalStatus.REJECTED || status == WithdrawalStatus.CANCELLED) {
            throw new InvalidTransactionException("Withdrawal cannot be cancelled");
        }
        status = WithdrawalStatus.CANCELLED;
    }
    public void reject(WarehouseManager manager, String reason) {
        batch.getWarehouse().requireAssigned(manager, Operation.APPROVE);
        requireSubmitted();
        Checks.text(reason, "Rejection reason");
        status = WithdrawalStatus.REJECTED;
    }
    private void requireSubmitted() {
        if (status != WithdrawalStatus.SUBMITTED) { throw new InvalidTransactionException("Withdrawal is not submitted"); }
    }
    void markExecuted() { status = WithdrawalStatus.EXECUTED; }
    public String getId() { return id; }
    public StorageBatch getBatch() { return batch; }
    public BigDecimal getQuantityKg() { return quantityKg; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getApprovedAt() { return approvedAt; }
    public WithdrawalStatus getStatus() { return status; }
}

