package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;

public final class WarehouseManager extends User {
    public WarehouseManager(String id, String email, String name, AccountStatus status) {
        super(id, email, name, status);
    }
    @Override
    public Role getRole() { return Role.WAREHOUSE_MANAGER; }
    @Override
    public boolean canPerform(Operation operation) {
        // Coarse capability only: warehouse assignment is checked separately.
        return isActive() && (operation == Operation.INSPECT
                || operation == Operation.DEPOSIT
                || operation == Operation.RELEASE
                || operation == Operation.APPROVE
                || operation == Operation.MANAGE_BILLING);
    }
}

