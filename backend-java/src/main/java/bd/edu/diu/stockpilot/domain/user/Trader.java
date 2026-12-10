package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.StorageRequest;
import bd.edu.diu.stockpilot.util.Checks;

public final class Trader extends Customer {
    public Trader(String id, String email, String name, AccountStatus status, String phone, String address) {
        super(id, email, name, status, phone, address);
    }
    @Override
    public Role getRole() { return Role.TRADER; }

    @Override
    public void validateStorageRequest(StorageRequest request) {
        validateOwnership(request);
        // Overriding supplies the trader's acquired-lot evidence requirement.
        Checks.text(request.getSupplierLotReference(), "Supplier/lot reference");
    }
}

