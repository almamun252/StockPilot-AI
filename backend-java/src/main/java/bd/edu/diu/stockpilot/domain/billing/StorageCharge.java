package bd.edu.diu.stockpilot.domain.billing;

import bd.edu.diu.stockpilot.domain.storage.StorageBatch;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class StorageCharge {
    private final String id;
    private final StorageBatch batch;
    private final Instant start;
    private final Instant end;
    private final BigDecimal quantityKg;
    private final BigDecimal amount;
    private String invoiceId;

    public StorageCharge(StorageBatch batch, Instant start, Instant end, BigDecimal quantityKg, BigDecimal amount) {
        this.id = UUID.randomUUID().toString();
        this.batch = Objects.requireNonNull(batch);
        this.start = Checks.instant(start);
        this.end = Checks.instant(end);
        this.quantityKg = Checks.quantity(quantityKg);
        this.amount = Checks.money(amount);
        if (!end.isAfter(start)) { throw new IllegalArgumentException("A closed charge must have positive duration"); }
    }
    void claimFor(String invoiceId) {
        if (this.invoiceId != null) { throw new InvalidTransactionException("Charge already belongs to an invoice item"); }
        this.invoiceId = invoiceId;
    }
    void unclaimFrom(String invoiceId) {
        if (!Objects.equals(this.invoiceId, invoiceId)) { throw new InvalidTransactionException("Invoice does not own this charge"); }
        this.invoiceId = null;
    }
    public String getId() { return id; }
    public StorageBatch getBatch() { return batch; }
    public Instant getStart() { return start; }
    public Instant getEnd() { return end; }
    public BigDecimal getQuantityKg() { return quantityKg; }
    public BigDecimal getAmount() { return amount; }
}

