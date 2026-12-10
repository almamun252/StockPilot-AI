package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.exception.*;
import bd.edu.diu.stockpilot.domain.product.Product;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public abstract class StorageUnit {
    private final String id;
    private final BigDecimal capacityKg;
    private final StorageConditions conditions;
    private Warehouse warehouse;
    private final List<StorageBatch> batches = new ArrayList<>();
    private final List<StorageRate> rates = new ArrayList<>();

    protected StorageUnit(String id, BigDecimal capacityKg, StorageConditions conditions) {
        this.id = Checks.id(id);
        this.capacityKg = Checks.quantity(capacityKg);
        this.conditions = Objects.requireNonNull(conditions);
    }

    public abstract StorageType getStorageType();
    public abstract boolean isCompatible(Product product);
    public abstract BigDecimal additionalRate(StorageRate rate);

    protected boolean environmentMatches(Product product, boolean airflow) {
        Objects.requireNonNull(product);
        StorageConditions needed = product.getRequirements();
        return product.allows(getStorageType()) && needed.hasAirflow() == airflow
                && conditions.getMinimumCelsius().compareTo(needed.getMinimumCelsius()) >= 0
                && conditions.getMaximumCelsius().compareTo(needed.getMaximumCelsius()) <= 0;
    }

    public BigDecimal effectiveRate(StorageRate rate) {
        if (!id.equals(rate.getUnitId())) {
            throw new IllegalArgumentException("Rate belongs to another storage unit");
        }
        // Runtime polymorphism selects the actual equipment's charge component.
        return rate.getBaseRate().add(additionalRate(rate));
    }

    public synchronized void registerRate(StorageRate rate) {
        effectiveRate(rate);
        for (StorageRate existing : rates) {
            if (existing.getId().equals(rate.getId()) || existing.getEffectiveFrom().equals(rate.getEffectiveFrom())) {
                throw new InvalidTransactionException("Duplicate rate identity or effective instant");
            }
        }
        rates.add(rate);
    }

    private StorageRate rateAt(Instant at) {
        StorageRate selected = null;
        for (StorageRate rate : rates) {
            if (!rate.getEffectiveFrom().isAfter(at)
                    && (selected == null || rate.getEffectiveFrom().isAfter(selected.getEffectiveFrom()))) {
                selected = rate;
            }
        }
        if (selected == null) { throw new InvalidTransactionException("No effective rate exists"); }
        return selected;
    }

    public synchronized StorageBatch store(String batchId, StockDeposit deposit, LocalDate expiresOn) {
        if (warehouse == null || warehouse != deposit.getRequest().getWarehouse()) {
            throw new InvalidTransactionException("Allocation must use the requested warehouse");
        }
        if (!isCompatible(deposit.getRequest().getProduct())) {
            throw new IncompatibleStorageException("Product requirements do not match this storage mode/profile");
        }
        if (deposit.getRequest().getStatus() != bd.edu.diu.stockpilot.domain.enums.RequestStatus.APPROVED) {
            throw new InvalidTransactionException("Only an approved, not-yet-deposited request can be allocated");
        }
        // Recheck mutable account state at allocation, not just when intake evidence was constructed.
        deposit.getRequest().getOwner().validateStorageRequest(deposit.getRequest());
        for (StorageBatch existing : batches) {
            if (existing.getId().equals(batchId) || existing.getDeposit().getId().equals(deposit.getId())) {
                throw new InvalidTransactionException("Duplicate batch or deposit");
            }
        }
        checkCapacity(getOccupiedCapacityKg(), deposit.getAcceptedKg());
        StorageBatch batch = new StorageBatch(batchId, deposit, this, rateAt(deposit.getDepositedAt()), expiresOn);
        deposit.getRequest().markDeposited();
        batches.add(batch);
        return batch;
    }

    public void checkCapacity(BigDecimal occupiedKg, BigDecimal incomingKg) {
        BigDecimal incoming = Checks.quantity(incomingKg);
        Objects.requireNonNull(occupiedKg);
        if (occupiedKg.signum() < 0) { throw new IllegalArgumentException("Occupied quantity cannot be negative"); }
        if (occupiedKg.add(incoming).compareTo(capacityKg) > 0) {
            throw new CapacityExceededException("Storage unit capacity would be exceeded");
        }
    }

    synchronized void attachTo(Warehouse warehouse) {
        if (this.warehouse != null) { throw new IllegalStateException("Unit is already attached"); }
        this.warehouse = warehouse;
    }
    synchronized void detachFrom(Warehouse warehouse) {
        if (this.warehouse != warehouse || getOccupiedCapacityKg().signum() != 0) {
            throw new IllegalStateException("Only an empty unit can be detached from its warehouse");
        }
        this.warehouse = null;
    }
    public synchronized BigDecimal getOccupiedCapacityKg() {
        BigDecimal occupied = new BigDecimal("0.000");
        for (StorageBatch batch : batches) { occupied = occupied.add(batch.getRemainingKg()); }
        return occupied;
    }
    public BigDecimal getAvailableCapacityKg() { return capacityKg.subtract(getOccupiedCapacityKg()); }
    public String getId() { return id; }
    public BigDecimal getCapacityKg() { return capacityKg; }
    public StorageConditions getConditions() { return conditions; }
    public Warehouse getWarehouse() { return warehouse; }
    public List<StorageBatch> getBatches() { return List.copyOf(batches); }
}

