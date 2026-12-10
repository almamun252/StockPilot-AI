package bd.edu.diu.stockpilot.domain.billing;

import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;

public final class InvoicePayment {
    private final String id;
    private final BigDecimal amount;
    private final String receiptReference;
    private final Instant paidAt;
    InvoicePayment(String id, BigDecimal amount, String reference, Instant at) {
        this.id = Checks.id(id);
        this.amount = Checks.money(amount);
        if (amount.signum() <= 0) { throw new IllegalArgumentException("Payment must be positive"); }
        this.receiptReference = Checks.text(reference, "Receipt reference");
        this.paidAt = Checks.instant(at);
    }
    public String getId() { return id; }
    public BigDecimal getAmount() { return amount; }
    public String getReceiptReference() { return receiptReference; }
    public Instant getPaidAt() { return paidAt; }
}

