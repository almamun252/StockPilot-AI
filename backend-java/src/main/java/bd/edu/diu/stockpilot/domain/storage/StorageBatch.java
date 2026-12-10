package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.billing.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.*;
import bd.edu.diu.stockpilot.domain.product.Product;
import bd.edu.diu.stockpilot.domain.sales.SaleIntent;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.service.BillingService;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.time.*;
import java.util.*;

public final class StorageBatch {
    private final String id;
    private final StockDeposit deposit;
    private final StorageUnit unit;
    private final StorageRate rate;
    private final LocalDate expiresOn;
    private BigDecimal remainingKg;
    private BigDecimal remainingInitialCost;
    private BigDecimal remainingStorageCost = new BigDecimal("0.00");
    private Instant billedUntil;
    private long version;
    private final List<StorageCharge> charges = new ArrayList<>();
    private final List<StockMovement> movements = new ArrayList<>();
    private final List<StockRelease> releases = new ArrayList<>();
    private final List<QualityInspection> qualityInspections = new ArrayList<>();

    // Package access prevents a caller constructing an unallocated inventory batch.
    StorageBatch(String id, StockDeposit deposit, StorageUnit unit, StorageRate rate, LocalDate expiresOn) {
        this.id = Checks.id(id);
        this.deposit = Objects.requireNonNull(deposit);
        this.unit = Objects.requireNonNull(unit);
        this.rate = Objects.requireNonNull(rate);
        this.expiresOn = Objects.requireNonNull(expiresOn);
        if (expiresOn.isBefore(deposit.getDepositedAt().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate())) {
            throw new IllegalArgumentException("Expiry cannot precede intake date");
        }
        this.remainingKg = deposit.getAcceptedKg();
        this.remainingInitialCost = deposit.getInitialCost();
        this.billedUntil = deposit.getDepositedAt();
        movements.add(new StockMovement(id, deposit.getId(), MovementKind.DEPOSIT, remainingKg, billedUntil));
    }

    public synchronized Optional<StorageCharge> closeCharge(Instant end, BillingService billing) {
        Checks.instant(end);
        Objects.requireNonNull(billing);
        if (end.isBefore(billedUntil)) { throw new InvalidTransactionException("Billing cursor cannot move backwards"); }
        if (end.equals(billedUntil) || remainingKg.signum() == 0) { return Optional.empty(); }
        StorageCharge charge = calculateSegment(end, billing);
        BigDecimal newCost = Checks.money(remainingStorageCost.add(charge.getAmount()));
        charges.add(charge);
        remainingStorageCost = newCost;
        billedUntil = end;
        version++;
        return Optional.of(charge);
    }

    private StorageCharge calculateSegment(Instant end, BillingService billing) {
        BigDecimal amount = billing.calculateCharge(unit, rate, remainingKg, billedUntil, end);
        return new StorageCharge(this, billedUntil, end, remainingKg, amount);
    }

    public StockRelease withdraw(String releaseId, WithdrawalRequest request, User staff,
                                 Instant at, BillingService billing) {
        return executeRelease(releaseId, request, staff, at, billing, null, null);
    }

    public StockRelease withdrawForSale(String releaseId, SaleIntent intent, String saleId,
                                        User staff, Instant at, BillingService billing) {
        Objects.requireNonNull(intent);
        intent.validateExecution(at);
        return executeRelease(releaseId, intent.getWithdrawal(), staff, at, billing, intent, saleId);
    }

    private synchronized StockRelease executeRelease(String releaseId, WithdrawalRequest request, User staff,
                                                     Instant at, BillingService billing, SaleIntent intent, String saleId) {
        releaseId = Checks.id(releaseId);
        Checks.instant(at);
        Objects.requireNonNull(billing);
        getWarehouse().requireAssigned(staff, Operation.RELEASE);
        if (request.getBatch() != this || request.getStatus() != WithdrawalStatus.APPROVED
                || at.isBefore(request.getApprovedAt()) || at.isBefore(billedUntil)
                || !getOwner().canPerform(Operation.REQUEST_WITHDRAWAL)) {
            throw new InvalidTransactionException("Release requires approved request, active owner and valid current time");
        }
        for (StockRelease release : releases) {
            if (release.getId().equals(releaseId) || release.getWithdrawal().getId().equals(request.getId())) {
                throw new InvalidTransactionException("Duplicate physical release or withdrawal ID");
            }
        }
        BigDecimal quantity = request.getQuantityKg();
        // Encapsulation: all stock reductions pass this invariant; there is no quantity setter.
        if (quantity.compareTo(remainingKg) > 0) {
            throw new InsufficientStockException("Requested withdrawal exceeds remaining stock");
        }
        StorageCharge pending = at.equals(billedUntil) ? null : calculateSegment(at, billing);
        BigDecimal availableCost = Checks.money(remainingStorageCost.add(pending == null ? BigDecimal.ZERO : pending.getAmount()));
        BigDecimal initialShare = allocate(remainingInitialCost, quantity, remainingKg);
        BigDecimal storageShare = allocate(availableCost, quantity, remainingKg);
        StockRelease release = new StockRelease(releaseId, request, quantity, at, staff.getId(), initialShare, storageShare);
        if (intent != null) {
            // Stage sale validation before changing batch state: failures cannot leave a half-release.
            release.recordDirectSale(saleId, intent, at);
        }
        StockMovement movement = new StockMovement(id, releaseId, MovementKind.RELEASE, quantity, at);
        if (pending != null) { charges.add(pending); }
        remainingKg = remainingKg.subtract(quantity);
        remainingInitialCost = remainingInitialCost.subtract(initialShare);
        remainingStorageCost = availableCost.subtract(storageShare);
        billedUntil = at;
        releases.add(release);
        movements.add(movement);
        version++;
        request.markExecuted();
        if (intent != null) { intent.markExecuted(release); }
        return release;
    }

    static BigDecimal allocate(BigDecimal cost, BigDecimal part, BigDecimal whole) {
        if (part.compareTo(whole) == 0) { return cost; }
        return cost.multiply(part).divide(whole, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP);
    }

    public synchronized void recordQuality(QualityInspection inspection) {
        if (!id.equals(inspection.getBatchId())) { throw new IllegalArgumentException("Inspection belongs to another batch"); }
        if (!qualityInspections.isEmpty() && inspection.getInspectedAt().isBefore(
                qualityInspections.get(qualityInspections.size() - 1).getInspectedAt())) {
            throw new IllegalArgumentException("Quality records must be chronological");
        }
        qualityInspections.add(inspection);
    }
    public String getId() { return id; }
    public StockDeposit getDeposit() { return deposit; }
    public StorageUnit getUnit() { return unit; }
    public StorageRate getRate() { return rate; }
    public LocalDate getExpiresOn() { return expiresOn; }
    // Association: ownership is derived from the accepted customer request, never from warehouse operator.
    public Customer getOwner() { return deposit.getRequest().getOwner(); }
    public Product getProduct() { return deposit.getRequest().getProduct(); }
    public Warehouse getWarehouse() { return deposit.getRequest().getWarehouse(); }
    public BigDecimal getRemainingKg() { return remainingKg; }
    public BigDecimal getRemainingInitialCost() { return remainingInitialCost; }
    public BigDecimal getRemainingStorageCost() { return remainingStorageCost; }
    public Instant getBilledUntil() { return billedUntil; }
    public long getVersion() { return version; }
    public List<StorageCharge> getCharges() { return List.copyOf(charges); }
    public List<StockMovement> getMovements() { return List.copyOf(movements); }
    public List<StockRelease> getReleases() { return List.copyOf(releases); }
    public List<QualityInspection> getQualityInspections() { return List.copyOf(qualityInspections); }
}

