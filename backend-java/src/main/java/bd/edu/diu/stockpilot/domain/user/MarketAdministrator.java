package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;

/** Inheritance grants market responsibilities without granting system or financial privileges. */
public final class MarketAdministrator extends User {
  public MarketAdministrator(String id, String email, String name, AccountStatus status) {
    super(id, email, name, status);
  }

  @Override
  public Role getRole() {
    return Role.MARKET_ADMIN;
  }

  @Override
  public boolean canPerform(Operation operation) {
    return isActive()
        && (operation == Operation.MANAGE_MARKETS || operation == Operation.REPORT_MARKET_PRICE);
  }
}
