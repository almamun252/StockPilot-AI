package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Validates the declared cost breakdown and totals only the amounts actually entered. */
public final class RegistrationCosts {
    private final BigDecimal acquisition;
    private final BigDecimal transport;
    private final BigDecimal handling;

    public RegistrationCosts(BigDecimal acquisition, BigDecimal transport, BigDecimal handling) {
        this.acquisition = valid(acquisition, "acquisitionBdt");
        this.transport = valid(transport, "transportBdt");
        this.handling = valid(handling, "handlingBdt");
    }

    public BigDecimal totalKnown() {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal cost : new BigDecimal[]{acquisition, transport, handling}) {
            if (cost != null) total = total.add(cost);
        }
        return valid(total, "acquisitionBdt");
    }

    public boolean confirmedComplete(boolean requested) {
        if (!requested) return false;
        Map<String,String> missing = new LinkedHashMap<>();
        if (acquisition == null) missing.put("acquisitionBdt", "EXPLICIT_COST_REQUIRED");
        if (transport == null) missing.put("transportBdt", "EXPLICIT_COST_REQUIRED");
        if (handling == null) missing.put("handlingBdt", "EXPLICIT_COST_REQUIRED");
        if (!missing.isEmpty()) throw new InputProblem("INCOMPLETE_COSTS", missing);
        return true;
    }

    private static BigDecimal valid(BigDecimal value, String field) {
        if (value == null) return null;
        try {
            return Checks.money(value);
        } catch (IllegalArgumentException | ArithmeticException error) {
            throw new InputProblem("VALIDATION_FAILED", Map.of(field, "NONNEGATIVE_COST_REQUIRED"));
        }
    }

    private static BigDecimal decimal(Map<String,?> fields, String key) {
        Object value = fields.get(key);
        if (value == null || value.toString().isBlank()) return null;
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException error) {
            throw new InputProblem("VALIDATION_FAILED", Map.of(key, "NONNEGATIVE_COST_REQUIRED"));
        }
    }

    public static Map<String,Object> preview(Map<String,?> fields) {
        BigDecimal acquisition = decimal(fields, "acquisitionBdt");
        BigDecimal rate = decimal(fields, "priceBdtPerKg");
        if (rate != null) {
            try {
                BigDecimal quantity = Checks.quantity(decimal(fields, "quantityKg"));
                acquisition = Checks.roundedMoney(quantity.multiply(Checks.rate(rate)));
            } catch (IllegalArgumentException | ArithmeticException | NullPointerException error) {
                throw new InputProblem("VALIDATION_FAILED", Map.of("priceBdtPerKg", "CHECK_UNIT_COST"));
            }
        }
        var costs = new RegistrationCosts(acquisition, decimal(fields,"transportBdt"), decimal(fields,"handlingBdt"));
        Map<String,Object> view = new LinkedHashMap<>();
        view.put("acquisitionBdt", costs.acquisition == null ? null : costs.acquisition.toPlainString());
        view.put("totalKnownBdt", costs.acquisition == null && costs.transport == null && costs.handling == null
            ? null : costs.totalKnown().toPlainString());
        return view;
    }
}

