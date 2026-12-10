package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.domain.user.Customer;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class StockRelease {
    private final String id;
    private final WithdrawalRequest withdrawal;
    private final BigDecimal quantityKg;
    private final Instant releasedAt;
    private final String releasedBy;
    private final BigDecimal initialCost;
    private final BigDecimal storageCost;
    private BigDecimal unsoldKg;
    private BigDecimal unallocatedInitialCost;
    private BigDecimal unallocatedStorageCost;
    private final List<SalesTransaction> sales = new ArrayList<>();

    StockRelease(String id, WithdrawalRequest withdrawal, BigDecimal quantityKg, Instant at,
                 String actorId, BigDecimal initialCost, BigDecimal storageCost) {
        this.id = Checks.id(id);
        this.withdrawal = Objects.requireNonNull(withdrawal);
        this.quantityKg = Checks.quantity(quantityKg);
        this.releasedAt = Checks.instant(at);
        this.releasedBy = Checks.id(actorId);
        this.initialCost = Checks.money(initialCost);
        this.storageCost = Checks.money(storageCost);
        this.unsoldKg = this.quantityKg;
        this.unallocatedInitialCost = this.initialCost;
        this.unallocatedStorageCost = this.storageCost;
    }

    public synchronized SalesTransaction recordSale(String saleId, Customer seller, BigDecimal quantity,
                                                     BigDecimal revenue, BigDecimal transport, BigDecimal other, Instant at) {
        return allocateSale(saleId, seller, quantity, revenue, transport, other, at, SaleOrigin.AFTER_WITHDRAWAL, null);
    }
    synchronized void recordDirectSale(String saleId, SaleIntent intent, Instant at) {
        intent.validateExecution(at);
        if (intent.getWithdrawal() != withdrawal) { throw new InvalidTransactionException("Intent belongs to another release"); }
        allocateSale(saleId, getBatch().getOwner(), quantityKg, intent.getRevenue(), intent.getTransportCost(),
                intent.getOtherCost(), at, SaleOrigin.WAREHOUSE_DIRECT, intent.getId());
    }
    private SalesTransaction allocateSale(String saleId, Customer seller, BigDecimal quantity,
                                         BigDecimal revenue, BigDecimal transport, BigDecimal other,
                                         Instant at, SaleOrigin origin, String intentId) {
        saleId = Checks.id(saleId);
        quantity = Checks.quantity(quantity);
        Checks.instant(at);
        if (!getBatch().getOwner().getId().equals(seller.getId()) || !seller.canPerform(Operation.RECORD_SALE)
                || at.isBefore(releasedAt) || quantity.compareTo(unsoldKg) > 0) {
            throw new InvalidTransactionException("Sale requires owner, released unsold quantity and valid time");
        }
        for (SalesTransaction sale : sales) {
            if (sale.getId().equals(saleId)) { throw new InvalidTransactionException("Duplicate sale ID"); }
        }
        BigDecimal initialShare = StorageBatch.allocate(unallocatedInitialCost, quantity, unsoldKg);
        BigDecimal storageShare = StorageBatch.allocate(unallocatedStorageCost, quantity, unsoldKg);
        SalesTransaction sale = new SalesTransaction(saleId, this, intentId, origin, quantity, revenue,
                transport, other, initialShare, storageShare, at);
        unsoldKg = unsoldKg.subtract(quantity);
        unallocatedInitialCost = unallocatedInitialCost.subtract(initialShare);
        unallocatedStorageCost = unallocatedStorageCost.subtract(storageShare);
        sales.add(sale);
        // Recording a sale deliberately never calls StorageBatch.withdraw.
        return sale;
    }
    public String getId() { return id; }
    public WithdrawalRequest getWithdrawal() { return withdrawal; }
    public StorageBatch getBatch() { return withdrawal.getBatch(); }
    public BigDecimal getQuantityKg() { return quantityKg; }
    public Instant getReleasedAt() { return releasedAt; }
    public String getReleasedBy() { return releasedBy; }
    public BigDecimal getInitialCost() { return initialCost; }
    public BigDecimal getStorageCost() { return storageCost; }
    public BigDecimal getUnsoldKg() { return unsoldKg; }
    public List<SalesTransaction> getSales() { return List.copyOf(sales); }
}

