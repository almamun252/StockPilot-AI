package bd.edu.diu.stockpilot.domain.market;

import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;

public final class ProfitAnalysis {
    private final BigDecimal revenue;
    private final BigDecimal initialCost;
    private final BigDecimal storageCost;
    private final BigDecimal transportCost;
    private final BigDecimal otherCost;
    private final String assumptions;

    public ProfitAnalysis(BigDecimal revenue, BigDecimal initial, BigDecimal storage,
                          BigDecimal transport, BigDecimal other, String assumptions) {
        this.revenue = Checks.money(revenue);
        this.initialCost = Checks.money(initial);
        this.storageCost = Checks.money(storage);
        this.transportCost = Checks.money(transport);
        this.otherCost = Checks.money(other);
        this.assumptions = Checks.text(assumptions, "Assumptions");
        Checks.money(getTotalCost());
    }
    public BigDecimal getTotalCost() { return initialCost.add(storageCost).add(transportCost).add(otherCost); }
    public BigDecimal getNetProfit() { return revenue.subtract(getTotalCost()); }
    public BigDecimal getRevenue() { return revenue; }
    public BigDecimal getInitialCost() { return initialCost; }
    public BigDecimal getStorageCost() { return storageCost; }
    public BigDecimal getTransportCost() { return transportCost; }
    public BigDecimal getOtherCost() { return otherCost; }
    public String getAssumptions() { return assumptions; }
}

