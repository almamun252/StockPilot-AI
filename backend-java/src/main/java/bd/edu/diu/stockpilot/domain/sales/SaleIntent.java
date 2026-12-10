package bd.edu.diu.stockpilot.domain.sales;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.Customer;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class SaleIntent {
    private final String id;
    private final WithdrawalRequest withdrawal;
    private final BigDecimal revenue;
    private final BigDecimal transportCost;
    private final BigDecimal otherCost;
    private final Instant submittedAt;
    private boolean executed;
    private boolean cancelled;

    public SaleIntent(String id, WithdrawalRequest withdrawal, Customer owner, BigDecimal revenue,
                      BigDecimal transport, BigDecimal other, Instant at) {
        this.id = Checks.id(id);
        this.withdrawal = Objects.requireNonNull(withdrawal);
        this.revenue = Checks.money(revenue);
        this.transportCost = Checks.money(transport);
        this.otherCost = Checks.money(other);
        this.submittedAt = Checks.instant(at);
        if (!withdrawal.getBatch().getOwner().getId().equals(owner.getId())
                || !owner.canPerform(Operation.RECORD_SALE)) {
            throw new InvalidTransactionException("Only the active product owner can confirm sale terms");
        }
        validateExecution(at);
    }
    public void validateExecution(Instant at) {
        Checks.instant(at);
        if (executed || cancelled || withdrawal.getStatus() != WithdrawalStatus.APPROVED
                || at.isBefore(withdrawal.getApprovedAt()) || at.isBefore(submittedAt)) {
            throw new InvalidTransactionException("Sale intent needs approved, unexecuted withdrawal and valid time");
        }
    }
    public void markExecuted(StockRelease release) {
        boolean found = false;
        for (SalesTransaction sale : release.getSales()) {
            if (id.equals(sale.getIntentId())) { found = true; }
        }
        if (executed || release.getWithdrawal() != withdrawal || !found) {
            throw new InvalidTransactionException("Intent can only follow its completed sale");
        }
        executed = true;
    }
    public String getId() { return id; }
    public void cancel(Customer owner) {
        if (executed || cancelled || !withdrawal.getBatch().getOwner().getId().equals(owner.getId())) {
            throw new InvalidTransactionException("Sale intent cannot be cancelled");
        }
        cancelled = true;
    }
    public boolean isPending() { return !executed && !cancelled; }
    public WithdrawalRequest getWithdrawal() { return withdrawal; }
    public BigDecimal getRevenue() { return revenue; }
    public BigDecimal getTransportCost() { return transportCost; }
    public BigDecimal getOtherCost() { return otherCost; }
    public Instant getSubmittedAt() { return submittedAt; }
    public boolean isExecuted() { return executed; }
}

