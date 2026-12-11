package bd.edu.diu.stockpilot.domain.owned;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.math.RoundingMode;
/** Encapsulates remaining quantity and residual investment for directly managed stock. */
public final class OwnedStock {
    private BigDecimal remainingKg;
    private BigDecimal remainingCost;
    public OwnedStock(BigDecimal remainingKg, BigDecimal remainingCost) {
        if (remainingKg.signum() < 0) throw new IllegalArgumentException("Negative stock");
        this.remainingKg = remainingKg;
        this.remainingCost = Checks.money(remainingCost);
    }
    public BigDecimal getRemainingKg() {
        return remainingKg;
    }
    public BigDecimal getRemainingCost() {
        return remainingCost;
    }
    public BigDecimal allocatedCost(BigDecimal quantity) {
        if(quantity==null) throw new IllegalArgumentException("Quantity is required");
        Checks.quantity(quantity);
        if (quantity.compareTo(remainingKg) > 0) throw new IllegalArgumentException("Sale exceeds remaining stock");
        // The final sale takes the residual paisa, conserving the complete recorded investment.
        return quantity.compareTo(remainingKg) == 0 ? remainingCost
        : remainingCost.multiply(quantity).divide(remainingKg, 2, RoundingMode.HALF_UP);
    }
    public BigDecimal sell(BigDecimal quantity) {
        BigDecimal allocated = allocatedCost(quantity);
        remainingKg = remainingKg.subtract(quantity);
        remainingCost = remainingCost.subtract(allocated);
        return allocated;
    }
    public void addExpense(BigDecimal amount) {
        remainingCost = Checks.money(remainingCost.add(Checks.money(amount)));
    }
}
