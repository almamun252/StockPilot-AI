package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.StorageRequest;

public final class Farmer extends Customer {
    public Farmer(String id, String email, String name, AccountStatus status, String phone, String address) {
        // super reuses parent identity/contact validation instead of duplicating fields.
        super(id, email, name, status, phone, address);
    }
    @Override
    public Role getRole() { return Role.FARMER; }

    @Override
    public void validateStorageRequest(StorageRequest request) {
        validateOwnership(request);
        if (!request.isOwnProduce() || request.getHarvestOn() == null
                || request.getHarvestOn().isAfter(request.getSubmittedDate())) {
            throw new IllegalArgumentException("Farmer request requires own produce and a nonfuture harvest date");
        }
    }
}

