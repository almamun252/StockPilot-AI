package bd.edu.diu.stockpilot.domain.storage;

import bd.edu.diu.stockpilot.domain.enums.Operation;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.util.Checks;
import java.util.*;

public final class Warehouse {
    private final String id;
    private final String operatorId;
    private final String name;
    private final String location;
    private final List<StorageUnit> units = new ArrayList<>();
    private final Set<String> assignedUsers = new HashSet<>();

    public Warehouse(String id, String operatorId, String name, String location) {
        this.id = Checks.id(id);
        this.operatorId = Checks.id(operatorId);
        this.name = Checks.text(name, "Warehouse name");
        this.location = Checks.text(location, "Location");
    }
    public void assignStaff(User user) {
        if (!user.canPerform(Operation.INSPECT)) {
            throw new IllegalArgumentException("Only active operational staff/managers can be assigned");
        }
        assignedUsers.add(user.getId());
    }
    public void requireAssigned(User actor, Operation operation) {
        if (!actor.canPerform(operation) || !assignedUsers.contains(actor.getId())) {
            throw new IllegalArgumentException("Actor lacks active capability or warehouse assignment");
        }
    }
    public synchronized void attachUnit(StorageUnit unit) {
        Objects.requireNonNull(unit);
        for (StorageUnit existing : units) {
            if (existing.getId().equals(unit.getId())) {
                throw new IllegalStateException("Storage unit ID already attached");
            }
        }
        // Aggregation: attaching an existing unit does not create or own its lifetime.
        unit.attachTo(this);
        units.add(unit);
    }
    public synchronized StorageUnit detachEmptyUnit(String unitId) {
        for (StorageUnit unit : units) {
            if (unit.getId().equals(unitId)) {
                unit.detachFrom(this);
                units.remove(unit);
                return unit;
            }
        }
        throw new IllegalArgumentException("Unknown storage unit");
    }
    public String getId() { return id; }
    public String getOperatorId() { return operatorId; }
    public String getName() { return name; }
    public String getLocation() { return location; }
    public List<StorageUnit> getUnits() { return List.copyOf(units); }
}

