package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.domain.exception.InvalidTransactionException;
import bd.edu.diu.stockpilot.domain.sales.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** One local, in-memory operation boundary. No persistence or production concurrency claim. */
public final class InventoryService {
    private final BillingService billing;
    private final Map<String, StorageBatch> batches = new HashMap<>();
    private final Map<String, StockRelease> releases = new HashMap<>();
    private final Map<String, SalesTransaction> sales = new HashMap<>();
    private final Set<String> requestIds = new HashSet<>();
    private final Set<String> depositIds = new HashSet<>();
    private final Map<String, SaleIntent> intentsByWithdrawal = new HashMap<>();

    public InventoryService(BillingService billing) { this.billing = Objects.requireNonNull(billing); }

    public synchronized StorageBatch deposit(String batchId, StockDeposit deposit, StorageUnit unit, LocalDate expiry) {
        batchId = Checks.id(batchId);
        if (batches.containsKey(batchId) || depositIds.contains(deposit.getId())
                || requestIds.contains(deposit.getRequest().getId())) {
            throw new InvalidTransactionException("Duplicate intake identity");
        }
        StorageBatch batch = unit.store(batchId, deposit, expiry);
        batches.put(batchId, batch);
        depositIds.add(deposit.getId());
        requestIds.add(deposit.getRequest().getId());
        return batch;
    }
    public synchronized void submitSaleIntent(SaleIntent intent) {
        requireBatch(intent.getWithdrawal().getBatch());
        if (intentsByWithdrawal.containsKey(intent.getWithdrawal().getId())) {
            throw new InvalidTransactionException("Withdrawal already has a sale intent");
        }
        intentsByWithdrawal.put(intent.getWithdrawal().getId(), intent);
    }
    public synchronized StockRelease release(String releaseId, WithdrawalRequest request, User staff, Instant at) {
        requireBatch(request.getBatch());
        releaseId = Checks.id(releaseId);
        if (releases.containsKey(releaseId)) { throw new InvalidTransactionException("Duplicate release ID"); }
        SaleIntent intent = intentsByWithdrawal.get(request.getId());
        if (intent != null && intent.isPending()) { throw new InvalidTransactionException("Execute or cancel the confirmed direct-sale intent first"); }
        StockRelease release = request.getBatch().withdraw(releaseId, request, staff, at, billing);
        releases.put(releaseId, release);
        return release;
    }
    public synchronized StockRelease executeDirectSale(String releaseId, SaleIntent intent, String saleId,
                                                       User staff, Instant at) {
        requireBatch(intent.getWithdrawal().getBatch());
        releaseId = Checks.id(releaseId);
        saleId = Checks.id(saleId);
        if (releases.containsKey(releaseId) || sales.containsKey(saleId)
                || intentsByWithdrawal.get(intent.getWithdrawal().getId()) != intent) {
            throw new InvalidTransactionException("Duplicate transaction or unregistered owner-confirmed intent");
        }
        StockRelease release = intent.getWithdrawal().getBatch().withdrawForSale(releaseId, intent, saleId, staff, at, billing);
        releases.put(releaseId, release);
        sales.put(saleId, release.getSales().get(0));
        return release;
    }
    public synchronized SalesTransaction recordSale(String saleId, StockRelease release, Customer owner,
                                                    BigDecimal quantity, BigDecimal revenue,
                                                    BigDecimal transport, BigDecimal other, Instant at) {
        saleId = Checks.id(saleId);
        if (releases.get(release.getId()) != release || sales.containsKey(saleId)) {
            throw new InvalidTransactionException("Unknown release or duplicate sale identity");
        }
        SalesTransaction sale = release.recordSale(saleId, owner, quantity, revenue, transport, other, at);
        sales.put(saleId, sale);
        return sale;
    }
    private void requireBatch(StorageBatch batch) {
        if (batches.get(batch.getId()) != batch) { throw new InvalidTransactionException("Use the registered canonical batch"); }
    }
    public List<StorageBatch> getBatches() { return List.copyOf(batches.values()); }
    public List<SalesTransaction> getSales() { return List.copyOf(sales.values()); }
}

