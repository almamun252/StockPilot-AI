package bd.edu.diu.stockpilot.domain.billing;

import java.math.BigDecimal;

// Composition: package-private construction; only Invoice exposes item creation.
public final class InvoiceItem {
    private final String id;
    private final String invoiceId;
    private final String description;
    private final BigDecimal amount;
    private final StorageCharge charge;
    InvoiceItem(String id, String invoiceId, String description, BigDecimal amount, StorageCharge charge) {
        this.id = id;
        this.invoiceId = invoiceId;
        this.description = description;
        this.amount = amount;
        this.charge = charge;
    }
    public String getId() { return id; }
    public String getInvoiceId() { return invoiceId; }
    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
    public StorageCharge getCharge() { return charge; }
}

