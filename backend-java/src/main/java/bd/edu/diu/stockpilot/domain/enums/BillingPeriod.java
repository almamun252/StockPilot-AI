package bd.edu.diu.stockpilot.domain.enums;

public enum BillingPeriod {
    DAILY(86400), MONTHLY_30_DAY(2592000);
    private final long seconds;
    BillingPeriod(long seconds) { this.seconds = seconds; }
    public long getSeconds() { return seconds; }
}

