package bd.edu.diu.stockpilot;

import bd.edu.diu.stockpilot.demo.DemoData;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import static bd.edu.diu.stockpilot.demo.DemoData.*;
import static org.junit.jupiter.api.Assertions.*;

class StorageAndInventoryTest {
    @Test void sameProductForTwoCustomersKeepsSeparateOwnedBatches() {
        DemoData data = new DemoData();
        StorageRequest request = data.request("second-owner",data.trader,data.product,"100",START);
        StockDeposit deposit = new StockDeposit(id("second-deposit"),request,number("100"),number("1000"),data.staff,START);
        StorageBatch second = data.inventory.deposit(id("second-batch"),deposit,data.unit,LocalDate.of(2026,12,31));
        assertSame(data.product,second.getProduct());
        assertSame(data.trader,second.getOwner());
        assertSame(data.farmer,data.batch.getOwner());
        assertNotEquals(data.batch.getId(),second.getId());
        assertEquals(number("1100.000"),data.unit.getOccupiedCapacityKg());
    }
    @Test void zeroNegativeAndFractionalWithdrawalsAreRejectedBeforeRequestCreation() {
        DemoData data = new DemoData();
        assertThrows(IllegalArgumentException.class, () -> data.withdrawal("zero","0",day(1)));
        assertThrows(IllegalArgumentException.class, () -> data.withdrawal("negative","-1",day(1)));
        assertThrows(ArithmeticException.class, () -> data.withdrawal("fractional","0.0001",day(1)));
        assertEquals(number("1000.000"),data.batch.getRemainingKg());
    }
    @Test void managerCannotApproveIntakeWithoutInspection() {
        DemoData data = new DemoData();
        StorageRequest request = new StorageRequest(id("uninspected"),data.trader,data.product,data.warehouse,
                number("1"),START,null,false,"SYNTHETIC-LOT");
        assertThrows(InvalidTransactionException.class, () -> request.approve(data.manager,START));
        assertEquals(RequestStatus.SUBMITTED,request.getStatus());
    }
    @Test void allocationRechecksOwnerSuspendedAfterDepositEvidenceCreation() {
        DemoData data = new DemoData();
        StorageRequest request=data.request("pending-allocation",data.trader,data.product,"1",START);
        StockDeposit deposit=new StockDeposit(id("pending-deposit"),request,number("1"),BigDecimal.ZERO,data.staff,START);
        data.trader.changeStatus(AccountStatus.SUSPENDED);
        assertThrows(IllegalArgumentException.class, () -> data.inventory.deposit(id("pending-batch"),deposit,data.unit,LocalDate.of(2026,12,31)));
        assertEquals(RequestStatus.APPROVED,request.getStatus());
        assertEquals(number("1000.000"),data.unit.getOccupiedCapacityKg());
    }
    @Test void invalidAcceptedQuantityAndExpiryDoNotConsumeApproval() {
        DemoData data = new DemoData();
        StorageRequest request=data.request("invalid-intake",data.trader,data.product,"1",START);
        assertThrows(InvalidTransactionException.class, () -> new StockDeposit(id("over"),request,number("2"),BigDecimal.ZERO,data.staff,START));
        StockDeposit deposit=new StockDeposit(id("valid"),request,number("1"),BigDecimal.ZERO,data.staff,START);
        assertThrows(IllegalArgumentException.class, () -> data.inventory.deposit(id("bad-expiry"),deposit,data.unit,LocalDate.of(2026,11,30)));
        assertEquals(RequestStatus.APPROVED,request.getStatus());
    }
    @Test void validDepositPreservesOwnerAndUsesCapacity() {
        DemoData data = new DemoData();
        assertSame(data.farmer, data.batch.getOwner());
        assertNotEquals(data.warehouse.getOperatorId(), data.batch.getOwner().getId());
        assertEquals(number("1000.000"), data.unit.getOccupiedCapacityKg());
        assertEquals(number("1000.000"), data.unit.getAvailableCapacityKg());
        assertEquals(MovementKind.DEPOSIT, data.batch.getMovements().get(0).getKind());
    }
    @Test void invalidCapacityIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new GeneralStorage(id("u"), number("0"), conditions("20", "25", false)));
        assertThrows(IllegalArgumentException.class, () -> new GeneralStorage(id("u"), number("-1"), conditions("20", "25", false)));
    }
    @Test void capacityFailureDoesNotConsumeRequestOrInventory() {
        DemoData data = new DemoData("1000", "1000", "20000", "0.50");
        StorageRequest request = data.request("extra", data.trader, data.product, "1", START);
        StockDeposit deposit = new StockDeposit(id("extra-deposit"), request, number("1"), number("10"), data.staff, START);
        assertThrows(CapacityExceededException.class, () -> data.inventory.deposit(id("extra-batch"), deposit, data.unit, LocalDate.of(2026,12,31)));
        assertEquals(RequestStatus.APPROVED, request.getStatus());
        assertEquals(1, data.unit.getBatches().size());
    }
    @Test void incompatibleAllocationLeavesCapacityUnchanged() {
        DemoData data = new DemoData();
        Product product = new Product(id("cold-product"), "Synthetic frozen", data.product.getCategory(),
                conditions("-30", "-10", false), Set.of(StorageType.COLD), 30);
        StorageRequest request = data.request("wrong-mode", data.trader, product, "1", START);
        StockDeposit deposit = new StockDeposit(id("wrong-deposit"), request, number("1"), BigDecimal.ZERO, data.staff, START);
        assertThrows(IncompatibleStorageException.class, () -> data.inventory.deposit(id("wrong-batch"), deposit, data.unit, LocalDate.of(2026,12,31)));
        assertEquals(number("1000.000"), data.unit.getOccupiedCapacityKg());
    }
    @Test void productRangeMustContainEntireEquipmentProfile() {
        DemoData data = new DemoData();
        Product narrow = new Product(id("narrow"), "Narrow", data.product.getCategory(), conditions("21", "24", false), Set.of(StorageType.GENERAL), 30);
        assertFalse(data.unit.isCompatible(narrow));
    }
    @Test void airflowCompatibilityIsMeaningfullyDifferent() {
        DemoData data = new DemoData();
        VentilatedStorage vent = new VentilatedStorage(id("vent"), number("10"), conditions("20", "25", true));
        Product airy = new Product(id("air"), "Airflow", data.product.getCategory(), conditions("0", "40", true), Set.of(StorageType.VENTILATED), 30);
        assertTrue(vent.isCompatible(airy));
        assertFalse(data.unit.isCompatible(airy));
        assertFalse(vent.isCompatible(data.product));
    }
    @Test void frozenAndRefrigeratedUseConfiguredDistinctModes() {
        DemoData data = new DemoData();
        StorageUnit frozen = new ColdStorage(id("frozen"), number("10"), conditions("-25", "-18", false));
        StorageUnit chilled = new RefrigeratedStorage(id("chilled"), number("10"), conditions("2", "8", false));
        Product item = new Product(id("chilled-item"), "Chilled", data.product.getCategory(), conditions("0", "10", false), Set.of(StorageType.REFRIGERATED), 30);
        assertFalse(frozen.isCompatible(item));
        assertTrue(chilled.isCompatible(item));
        assertThrows(IllegalArgumentException.class, () -> new ColdStorage(id("bad"), number("1"), conditions("2","8",false)));
    }
    @Test void partialReleaseBillsOldQuantityAndFreesCapacity() {
        DemoData data = new DemoData();
        StockRelease release = data.inventory.release(id("r"), data.withdrawal("one","400",day(3)), data.staff, day(3));
        assertEquals(number("600.000"), data.batch.getRemainingKg());
        assertEquals(number("1400.000"), data.unit.getAvailableCapacityKg());
        assertEquals(number("1500.00"), data.batch.getCharges().get(0).getAmount());
        assertEquals(number("600.00"), release.getStorageCost());
        assertSame(data.farmer, release.getBatch().getOwner());
    }
    @Test void fullReleaseStopsBillingAndPreservesHistory() {
        DemoData data = new DemoData();
        data.inventory.release(id("r"), data.withdrawal("all","1000",day(3)), data.staff, day(3));
        assertEquals(number("0.000"), data.batch.getRemainingKg());
        assertEquals(number("2000.000"), data.unit.getAvailableCapacityKg());
        assertTrue(data.batch.closeCharge(day(10), data.billing).isEmpty());
        assertEquals(2, data.batch.getMovements().size());
        assertThrows(UnsupportedOperationException.class, () -> data.batch.getMovements().clear());
    }
    @Test void excessiveReleaseHasNoPartialChargeOrStockEffects() {
        DemoData data = new DemoData();
        WithdrawalRequest request = data.withdrawal("excess", "1001", day(3));
        assertThrows(InsufficientStockException.class, () -> data.inventory.release(id("r"), request, data.staff, day(3)));
        assertEquals(number("1000.000"), data.batch.getRemainingKg());
        assertEquals(WithdrawalStatus.APPROVED, request.getStatus());
        assertTrue(data.batch.getCharges().isEmpty());
        assertEquals(1, data.batch.getMovements().size());
    }
    @Test void duplicateExecutionAndDuplicateLogicalWithdrawalAreRejected() {
        DemoData data = new DemoData();
        WithdrawalRequest request = data.withdrawal("same","100",day(1));
        data.inventory.release(id("r"), request, data.staff, day(1));
        assertThrows(InvalidTransactionException.class, () -> data.inventory.release(id("r2"), request, data.staff, day(1)));
        WithdrawalRequest clone = data.withdrawal("same","100",day(1));
        assertThrows(InvalidTransactionException.class, () -> data.inventory.release(id("r3"), clone, data.staff, day(1)));
        assertEquals(number("900.000"), data.batch.getRemainingKg());
    }
    @Test void anotherCustomerCannotWithdrawOwnersStock() {
        DemoData data = new DemoData();
        assertThrows(InvalidTransactionException.class, () -> new WithdrawalRequest(id("foreign"), data.batch, data.trader, number("1"), day(1)));
    }
    @Test void capabilityWithoutWarehouseAssignmentIsInsufficient() {
        DemoData data = new DemoData();
        WarehouseStaff outsider = new WarehouseStaff(id("outsider"), "out@example.invalid", "Outsider", AccountStatus.ACTIVE);
        WithdrawalRequest request = data.withdrawal("access","1",day(1));
        assertThrows(IllegalArgumentException.class, () -> data.inventory.release(id("r"),request,outsider,day(1)));
        assertEquals(number("1000.000"), data.batch.getRemainingKg());
    }
    @Test void aggregationPreservesDetachedUnitAndBlocksOccupiedDetach() {
        DemoData data = new DemoData();
        assertThrows(IllegalStateException.class, () -> data.warehouse.detachEmptyUnit(data.unit.getId()));
        data.inventory.release(id("all"), data.withdrawal("all","1000",day(1)), data.staff, day(1));
        StorageUnit independent = data.warehouse.detachEmptyUnit(data.unit.getId());
        assertSame(data.unit, independent);
        assertNull(independent.getWarehouse());
        Warehouse next = new Warehouse(id("new-w"), data.manager.getId(), "New", "Synthetic");
        next.attachUnit(independent);
        assertSame(next, independent.getWarehouse());
        assertEquals(number("2000.000"), independent.getCapacityKg());
    }
    @Test void oneUnitCannotBeSharedBetweenWarehouses() {
        DemoData data = new DemoData();
        Warehouse next = new Warehouse(id("next"), data.manager.getId(), "Next", "Synthetic");
        assertThrows(IllegalStateException.class, () -> next.attachUnit(data.unit));
        assertTrue(next.getUnits().isEmpty());
    }
    @Test void backwardsReleaseTimeIsRejectedWithoutMutation() {
        DemoData data = new DemoData();
        data.batch.closeCharge(day(3), data.billing);
        assertThrows(InvalidTransactionException.class, () -> data.inventory.release(id("r"), data.withdrawal("past","1",day(2)), data.staff, day(2)));
        assertEquals(1, data.batch.getCharges().size());
        assertEquals(number("1000.000"), data.batch.getRemainingKg());
    }
    @Test void duplicateRequestAcrossCanonicalIntakesIsRejected() {
        DemoData data = new DemoData();
        StorageRequest clone = data.request("first", data.farmer, data.product, "1", START);
        StockDeposit deposit = new StockDeposit(id("other-deposit"), clone, number("1"), BigDecimal.ZERO, data.staff, START);
        assertThrows(InvalidTransactionException.class, () -> data.inventory.deposit(id("other-batch"), deposit, data.unit, LocalDate.of(2026,12,31)));
    }
    @Test void qualityObservationDoesNotMutateInventory() {
        DemoData data = new DemoData();
        QualityInspection inspection = new QualityInspection(data.batch,data.staff,ProductCondition.AT_RISK,number("26"),4,day(1),"Synthetic observation");
        data.batch.recordQuality(inspection);
        assertEquals(ProductCondition.AT_RISK, data.batch.getQualityInspections().get(0).getCondition());
        assertEquals(number("1000.000"),data.batch.getRemainingKg());
        assertThrows(IllegalArgumentException.class, () -> new QualityInspection(data.batch,data.staff,ProductCondition.GOOD,number("20"),-1,day(1),"Bad"));
    }
}

