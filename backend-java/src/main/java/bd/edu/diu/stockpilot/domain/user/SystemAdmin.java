package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;

public final class SystemAdmin extends User {
    public SystemAdmin(String id, String email, String name, AccountStatus status) {
        super(id, email, name, status);
    }
    @Override
    public Role getRole() { return Role.SYSTEM_ADMIN; }
    @Override
    public boolean canPerform(Operation operation) {
        // Coarse capability only: warehouse assignment is checked separately.
        return isActive() && (operation == Operation.MANAGE_ACCOUNTS
                || operation == Operation.MANAGE_FACILITIES);
    }
}

