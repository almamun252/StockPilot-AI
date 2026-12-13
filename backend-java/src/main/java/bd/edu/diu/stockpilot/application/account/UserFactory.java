package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.*;

public final class UserFactory {
  // This boundary switch selects constructors, not role-specific business behavior.
  // Actual behavior remains polymorphic in the existing User descendants.
  public User create(
      String id,
      String email,
      String name,
      Role role,
      AccountStatus status,
      String phone,
      String address) {
    return switch (role) {
      case FARMER -> new Farmer(id, email, name, status, phone, address);
      case TRADER -> new Trader(id, email, name, status, phone, address);
      case WAREHOUSE_STAFF -> new WarehouseStaff(id, email, name, status);
      case WAREHOUSE_MANAGER -> new WarehouseManager(id, email, name, status);
      case MARKET_ADMIN -> new MarketAdministrator(id,email,name,status);
      case MARKET_REPRESENTATIVE -> new MarketRepresentative(id, email, name, status);
      case SYSTEM_ADMIN -> new SystemAdmin(id, email, name, status);
    };
  }

  public User updateProfile(User current, String name, String phone, String address) {
    String updatedName = name == null ? current.getDisplayName() : name;
    String updatedPhone = null;
    String updatedAddress = null;
    if (current instanceof Customer customer) {
      updatedPhone = phone == null ? customer.getPhone() : phone;
      updatedAddress = address == null ? customer.getAddress() : address;
    } else if (phone != null || address != null) {
      throw new AccountException(
          AccountException.Kind.INVALID, "Staff profiles support displayName only");
    }
    return create(
        current.getId(),
        current.getEmail(),
        updatedName,
        current.getRole(),
        current.getStatus(),
        updatedPhone,
        updatedAddress);
  }
}
