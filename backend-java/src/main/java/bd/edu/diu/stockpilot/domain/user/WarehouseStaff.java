package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;

public final class WarehouseStaff extends User {
    public WarehouseStaff(String id, String email, String name, AccountStatus status) {
        super(id, email, name, status);
    }
    @Override
    public Role getRole() { return Role.WAREHOUSE_STAFF; }
    @Override
    public boolean canPerform(Operation operation) {
        // Coarse capability only: warehouse assignment is checked separately.
        return isActive() && (operation == Operation.INSPECT
                || operation == Operation.DEPOSIT
                || operation == Operation.RELEASE);
    }
}

