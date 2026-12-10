package bd.edu.diu.stockpilot.application.catalog;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.storage.*;
import java.math.BigDecimal;
/** Constructor selection restores types; compatibility and rate behavior dispatch polymorphically. */
public final class StorageUnitFactory {
    public StorageUnit create(String id,StorageType type,BigDecimal capacity,StorageConditions conditions) {
        return switch (type) {
            case GENERAL -> new GeneralStorage(id,capacity,conditions);
            case COLD -> new ColdStorage(id,capacity,conditions);
            case REFRIGERATED -> new RefrigeratedStorage(id,capacity,conditions);
            case VENTILATED -> new VentilatedStorage(id,capacity,conditions);
        };
    }
}
