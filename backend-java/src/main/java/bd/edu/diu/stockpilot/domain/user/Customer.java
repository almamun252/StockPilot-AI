package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.StorageRequest;
import bd.edu.diu.stockpilot.util.Checks;

public abstract class Customer extends User {
    private final String phone;
    private final String address;

    protected Customer(String id, String email, String name, AccountStatus status, String phone, String address) {
        super(id, email, name, status);
        this.phone = Checks.text(phone, "Phone");
        this.address = Checks.text(address, "Address");
    }

    @Override
    public boolean canPerform(Operation operation) {
        return isActive() && (operation == Operation.REQUEST_STORAGE
                || operation == Operation.REQUEST_WITHDRAWAL || operation == Operation.RECORD_SALE);
    }

    protected void validateOwnership(StorageRequest request) {
        if (!getId().equals(request.getOwner().getId()) || !canPerform(Operation.REQUEST_STORAGE)) {
            throw new IllegalArgumentException("An active customer can submit only their own request");
        }
    }

    public abstract void validateStorageRequest(StorageRequest request);
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
}

