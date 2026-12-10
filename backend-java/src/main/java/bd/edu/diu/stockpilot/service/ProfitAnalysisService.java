package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.sales.SalesTransaction;
import bd.edu.diu.stockpilot.domain.storage.StorageBatch;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.*;

public final class ProfitAnalysisService {
    private final BillingService billing;
    public ProfitAnalysisService(BillingService billing) { this.billing = java.util.Objects.requireNonNull(billing); }
    public ProfitAnalysis analyze(StorageBatch batch, PriceForecast forecast) {
        return scenario(batch, forecast, BigDecimal.ZERO, "Zero transport cost explicitly assumed; ");
    }
    public ProfitAnalysis analyze(StorageBatch batch, PriceForecast forecast, BigDecimal transportCost) {
        return scenario(batch, forecast, transportCost, "Provided transport cost; ");
    }
    private ProfitAnalysis scenario(StorageBatch batch, PriceForecast forecast, BigDecimal transport, String note) {
        // Dependency: a forecast is used during this call, not stored or owned by this service.
        if (!forecast.getProductId().equals(batch.getProduct().getId()) || batch.getRemainingKg().signum() == 0
                || forecast.getTargetDate().isAfter(batch.getExpiresOn())) {
            throw new IllegalArgumentException("Scenario needs matching product, remaining stock and target within shelf life");
        }
        Instant target = forecast.getTargetDate().atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant();
        BigDecimal revenue = Checks.roundedMoney(batch.getRemainingKg().multiply(forecast.getPredictedPrice()));
        BigDecimal storage = Checks.money(batch.getRemainingStorageCost().add(billing.estimate(batch, target)));
        return new ProfitAnalysis(revenue, batch.getRemainingInitialCost(), storage, transport, BigDecimal.ZERO,
                note + forecast.getInputProvenance() + " scenario; sale at Dhaka target midnight, no loss model");
    }
    public ProfitAnalysis analyze(SalesTransaction sale) {
        // Warehouse invoice receipts are not customer sales revenue or another copy of storage expense.
        return new ProfitAnalysis(sale.getRevenue(), sale.getInitialCost(), sale.getStorageCost(),
                sale.getTransportCost(), sale.getOtherCost(), "Recorded sale; initial/storage cost allocated from its release");
    }
}

