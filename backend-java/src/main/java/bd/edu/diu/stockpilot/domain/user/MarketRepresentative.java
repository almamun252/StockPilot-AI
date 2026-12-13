package bd.edu.diu.stockpilot.domain.user;

import bd.edu.diu.stockpilot.domain.enums.*;

/** Specialization: a representative reports prices; market assignment is checked by the service. */
public final class MarketRepresentative extends User {
  public MarketRepresentative(String id, String email, String name, AccountStatus status) {
    super(id, email, name, status);
  }

  @Override
  public Role getRole() {
    return Role.MARKET_REPRESENTATIVE;
  }

  @Override
  public boolean canPerform(Operation operation) {
    return isActive() && operation == Operation.REPORT_MARKET_PRICE;
  }
}
