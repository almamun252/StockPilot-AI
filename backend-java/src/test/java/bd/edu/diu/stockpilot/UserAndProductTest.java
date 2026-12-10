package bd.edu.diu.stockpilot;

import bd.edu.diu.stockpilot.demo.DemoData;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.util.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Set;
import static bd.edu.diu.stockpilot.demo.DemoData.*;
import static org.junit.jupiter.api.Assertions.*;

class UserAndProductTest {
    @Test void validFarmerAndTraderHaveDistinctRoles() {
        DemoData data = new DemoData();
        assertEquals(Role.FARMER, data.farmer.getRole());
        assertEquals(Role.TRADER, data.trader.getRole());
        assertEquals("Synthetic Farmer", data.farmer.getDisplayName());
    }
    @Test void farmerRequiresOwnHarvestEvidence() {
        DemoData data = new DemoData();
        assertThrows(IllegalArgumentException.class, () -> new StorageRequest(id("bad-farm"), data.farmer, data.product,
                data.warehouse, number("1"), START, null, false, null));
    }
    @Test void farmerRejectsFutureHarvest() {
        DemoData data = new DemoData();
        assertThrows(IllegalArgumentException.class, () -> new StorageRequest(id("future"), data.farmer, data.product,
                data.warehouse, number("1"), START, java.time.LocalDate.of(2027, 1, 1), true, null));
    }
    @Test void traderRequiresSupplierLotInsteadOfHarvest() {
        DemoData data = new DemoData();
        StorageRequest request = new StorageRequest(id("trader-request"), data.trader, data.product, data.warehouse,
                number("10"), START, null, false, "SUPPLIER-LOT");
        assertSame(data.trader, request.getOwner());
        assertThrows(NullPointerException.class, () -> new StorageRequest(id("bad-trader"), data.trader, data.product,
                data.warehouse, number("10"), START, null, false, null));
    }
    @Test void suspendedCustomerCannotSubmit() {
        DemoData data = new DemoData();
        data.farmer.changeStatus(AccountStatus.SUSPENDED);
        assertFalse(data.farmer.canPerform(Operation.REQUEST_STORAGE));
        assertThrows(IllegalArgumentException.class, () -> data.request("suspended", data.farmer, data.product, "1", START));
    }
    @Test void staffManagerAndAdminCapabilitiesDiffer() {
        DemoData data = new DemoData();
        User[] users = {data.staff, data.manager, new SystemAdmin(id("admin"), "admin@example.invalid", "Admin", AccountStatus.ACTIVE)};
        assertTrue(users[0].canPerform(Operation.RELEASE));
        assertFalse(users[0].canPerform(Operation.APPROVE));
        assertTrue(users[1].canPerform(Operation.APPROVE));
        assertFalse(users[1].canPerform(Operation.MANAGE_ACCOUNTS));
        assertTrue(users[2].canPerform(Operation.MANAGE_ACCOUNTS));
        assertFalse(users[2].canPerform(Operation.RECORD_SALE));
    }
    @Test void UUIDAndEmailValidationRejectInvalidIdentity() {
        assertThrows(IllegalArgumentException.class, () -> new WarehouseStaff("not-uuid", "ok@example.invalid", "Staff", AccountStatus.ACTIVE));
        assertThrows(IllegalArgumentException.class, () -> new WarehouseStaff(id("staff"), "missing-at", "Staff", AccountStatus.ACTIVE));
    }
    @Test void controlledNameChangeRejectsBlankAndOversizedNames() {
        DemoData data = new DemoData();
        assertThrows(IllegalArgumentException.class, () -> data.farmer.changeDisplayName(" "));
        assertThrows(IllegalArgumentException.class, () -> data.farmer.changeDisplayName("x".repeat(121)));
        data.farmer.changeDisplayName(" Updated ");
        assertEquals("Updated", data.farmer.getDisplayName());
    }
    @Test void quantitiesAndPersistenceConversionsAreExact() {
        assertEquals(1234L, DecimalCodec.toGrams(number("1.234")));
        assertEquals(0L, DecimalCodec.toGrams(number("0.000")));
        assertEquals(123L, DecimalCodec.toPaisa(number("1.23")));
        assertEquals(1234567L, DecimalCodec.toRateMicros(number("1.234567")));
        assertThrows(ArithmeticException.class, () -> Checks.quantity(number("1.0001")));
        assertThrows(ArithmeticException.class, () -> Checks.money(number("1.001")));
    }
    @Test void nonpositiveOrOutOfRangeQuantitiesAreRejected() {
        for (String quantity : new String[]{"0", "-1", "1000000000.001"}) {
            assertThrows(IllegalArgumentException.class, () -> Checks.quantity(number(quantity)));
        }
    }
    @Test void productNeedsValidConfiguredRequirements() {
        ProductCategory category = new ProductCategory(id("category"), "Synthetic");
        assertThrows(IllegalArgumentException.class, () -> new Product(id("p"), "Item", category, conditions("0", "20", false), Set.of(), 30));
        assertThrows(IllegalArgumentException.class, () -> new Product(id("p"), "Item", category, conditions("0", "20", false), Set.of(StorageType.GENERAL), 0));
        assertThrows(IllegalArgumentException.class, () -> conditions("10", "0", false));
    }
    @Test void productStorageAllowlistIsDefensivelyCopied() {
        java.util.Set<StorageType> modes = new java.util.HashSet<>(Set.of(StorageType.GENERAL));
        Product product = new Product(id("p"), "Item", new ProductCategory(id("c"), "Synthetic"), conditions("0", "40", false), modes, 30);
        modes.clear();
        assertTrue(product.allows(StorageType.GENERAL));
    }
}

