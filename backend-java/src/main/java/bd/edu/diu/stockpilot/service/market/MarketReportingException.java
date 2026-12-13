package bd.edu.diu.stockpilot.service.market;

public final class MarketReportingException extends IllegalArgumentException {
  private final int status;

  public MarketReportingException(int status, String message) {
    super(message);
    this.status = status;
  }

  public int getStatus() {
    return status;
  }
}
