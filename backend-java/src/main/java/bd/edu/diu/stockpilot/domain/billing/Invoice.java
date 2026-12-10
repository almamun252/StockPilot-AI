package bd.edu.diu.stockpilot.domain.billing;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.storage.Warehouse;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class Invoice {
    private final String id;
    private final Customer owner;
    private final Warehouse warehouse;
    private final List<InvoiceItem> items = new ArrayList<>();
    private final List<InvoicePayment> payments = new ArrayList<>();
    private InvoiceStatus status = InvoiceStatus.DRAFT;
    private Instant issuedAt;

    public Invoice(String id, Customer owner, Warehouse warehouse) {
        this.id = Checks.id(id);
        this.owner = Objects.requireNonNull(owner);
        this.warehouse = Objects.requireNonNull(warehouse);
    }
    public synchronized InvoiceItem addStorageCharge(StorageCharge charge) {
        requireDraft();
        Objects.requireNonNull(charge);
        if (!charge.getBatch().getOwner().getId().equals(owner.getId())
                || !charge.getBatch().getWarehouse().getId().equals(warehouse.getId())
                || !charge.getBatch().getCharges().contains(charge)) {
            throw new InvalidTransactionException("Invoice needs a real closed charge for its owner and warehouse");
        }
        Checks.money(total().add(charge.getAmount()));
        charge.claimFor(id);
        InvoiceItem item = new InvoiceItem(UUID.randomUUID().toString(), id, "Storage charge",
                charge.getAmount(), charge);
        items.add(item);
        return item;
    }
    public synchronized InvoiceItem addHandlingCharge(String description, BigDecimal amount) {
        requireDraft();
        description = Checks.text(description, "Handling description");
        amount = Checks.money(amount);
        Checks.money(total().add(amount));
        InvoiceItem item = new InvoiceItem(UUID.randomUUID().toString(), id, description, amount, null);
        items.add(item);
        return item;
    }
    public synchronized void removeDraftItem(String itemId) {
        requireDraft();
        for (int index = 0; index < items.size(); index++) {
            InvoiceItem item = items.get(index);
            if (item.getId().equals(itemId)) {
                if (item.getCharge() != null) { item.getCharge().unclaimFrom(id); }
                items.remove(index);
                return;
            }
        }
        throw new IllegalArgumentException("Item does not belong to this invoice");
    }
    public synchronized void issue(WarehouseManager manager, Instant at) {
        warehouse.requireAssigned(manager, Operation.MANAGE_BILLING);
        requireDraft();
        if (items.isEmpty()) { throw new InvalidTransactionException("Cannot issue an empty invoice"); }
        Instant issueTime = Checks.instant(at);
        for (InvoiceItem item : items) {
            if (item.getCharge() != null && issueTime.isBefore(item.getCharge().getEnd())) {
                throw new InvalidTransactionException("Invoice cannot predate a billed charge");
            }
        }
        issuedAt = issueTime;
        status = InvoiceStatus.ISSUED;
    }
    public synchronized void recordPayment(String paymentId, BigDecimal amount, String reference,
                                           WarehouseManager manager, Instant at) {
        warehouse.requireAssigned(manager, Operation.MANAGE_BILLING);
        if (status != InvoiceStatus.ISSUED) { throw new InvalidTransactionException("Only issued invoices accept payment"); }
        InvoicePayment payment = new InvoicePayment(paymentId, amount, reference, at);
        if (at.isBefore(issuedAt) || payment.getAmount().compareTo(outstanding()) > 0) {
            throw new InvalidTransactionException("Payment cannot predate issue or exceed outstanding balance");
        }
        for (InvoicePayment existing : payments) {
            if (existing.getId().equals(payment.getId()) || existing.getReceiptReference().equals(payment.getReceiptReference())) {
                throw new InvalidTransactionException("Duplicate payment/receipt reference");
            }
        }
        payments.add(payment);
    }
    private void requireDraft() {
        if (status != InvoiceStatus.DRAFT) { throw new InvalidTransactionException("Issued invoice items are immutable"); }
    }
    public BigDecimal total() {
        BigDecimal total = new BigDecimal("0.00");
        for (InvoiceItem item : items) { total = total.add(item.getAmount()); }
        return Checks.money(total);
    }
    public BigDecimal paid() {
        BigDecimal total = new BigDecimal("0.00");
        for (InvoicePayment payment : payments) { total = total.add(payment.getAmount()); }
        return total;
    }
    public BigDecimal outstanding() { return total().subtract(paid()); }
    public String getPaymentState() {
        if (paid().signum() == 0 && outstanding().signum() > 0) { return "UNPAID"; }
        return outstanding().signum() == 0 ? "PAID" : "PARTIALLY_PAID";
    }
    public String getId() { return id; }
    public Customer getOwner() { return owner; }
    public Warehouse getWarehouse() { return warehouse; }
    public InvoiceStatus getStatus() { return status; }
    public Instant getIssuedAt() { return issuedAt; }
    public List<InvoiceItem> getItems() { return List.copyOf(items); }
    public List<InvoicePayment> getPayments() { return List.copyOf(payments); }
}

