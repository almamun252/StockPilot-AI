package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class StockDeposit {
    private final String id;
    private final StorageRequest request;
    private final BigDecimal acceptedKg;
    private final BigDecimal initialCost;
    private final String receivedBy;
    private final Instant depositedAt;

    public StockDeposit(String id, StorageRequest request, BigDecimal acceptedKg,
                        BigDecimal initialCost, User staff, Instant at) {
        this.id = Checks.id(id);
        this.request = Objects.requireNonNull(request);
        this.acceptedKg = Checks.quantity(acceptedKg);
        this.initialCost = Checks.money(initialCost);
        this.depositedAt = Checks.instant(at);
        request.getWarehouse().requireAssigned(staff, Operation.DEPOSIT);
        this.receivedBy = staff.getId();
        if (request.getStatus() != RequestStatus.APPROVED || acceptedKg.compareTo(request.getRequestedKg()) > 0
                || depositedAt.isBefore(request.getApprovedAt())
                || !request.getOwner().canPerform(Operation.REQUEST_STORAGE)) {
            throw new InvalidTransactionException("Deposit requires active owner, approved quantity and valid time");
        }
    }
    public String getId() { return id; }
    public StorageRequest getRequest() { return request; }
    public BigDecimal getAcceptedKg() { return acceptedKg; }
    public BigDecimal getInitialCost() { return initialCost; }
    public String getReceivedBy() { return receivedBy; }
    public Instant getDepositedAt() { return depositedAt; }
}

