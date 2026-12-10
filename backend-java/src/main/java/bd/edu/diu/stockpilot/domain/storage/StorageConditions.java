package bd.edu.diu.stockpilot.domain.storage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Configured environmental range, never an invented agricultural safety policy. */
public final class StorageConditions {
    private final BigDecimal minimumCelsius;
    private final BigDecimal maximumCelsius;
    private final boolean airflow;

    public StorageConditions(BigDecimal minimumCelsius, BigDecimal maximumCelsius, boolean airflow) {
        this.minimumCelsius = Objects.requireNonNull(minimumCelsius).setScale(2, RoundingMode.UNNECESSARY);
        this.maximumCelsius = Objects.requireNonNull(maximumCelsius).setScale(2, RoundingMode.UNNECESSARY);
        if (this.minimumCelsius.compareTo(this.maximumCelsius) > 0) {
            throw new IllegalArgumentException("Minimum temperature must not exceed maximum");
        }
        this.airflow = airflow;
    }
    public BigDecimal getMinimumCelsius() { return minimumCelsius; }
    public BigDecimal getMaximumCelsius() { return maximumCelsius; }
    public boolean hasAirflow() { return airflow; }
}

