package bd.edu.diu.stockpilot.application.operations;
import bd.edu.diu.stockpilot.domain.enums.ProductCondition;
import bd.edu.diu.stockpilot.domain.storage.StorageConditions;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Explainable configured rules, not a scientifically validated prediction. */
public final class QualityRiskPolicy {
    private final int warningDays;
    private final long maximumAgeHours;
    public QualityRiskPolicy(int warningDays,long maximumAgeHours) {
        if (warningDays<0 || maximumAgeHours<0) { throw new IllegalArgumentException("Risk configuration cannot be negative"); }
        this.warningDays=warningDays; this.maximumAgeHours=maximumAgeHours;
    }
    public Map<String,Object> assess(LocalDate expiry,LocalDate review,Instant inspected,ProductCondition condition,
            BigDecimal temperature,BigDecimal damaged,Integer remainingDays,StorageConditions configured,Instant now) {
        LocalDate today=now.atZone(ZoneId.of("Asia/Dhaka")).toLocalDate();
        List<String> reasons=new ArrayList<>(); String level="LOW";
        if (today.isAfter(expiry)) { reasons.add("CONFIGURED_EXPIRY_PASSED"); level="HIGH"; }
        else if (!today.plusDays(warningDays).isBefore(expiry)) { reasons.add("CONFIGURED_EXPIRY_WARNING"); level="ELEVATED"; }
        if (review!=null && !today.plusDays(warningDays).isBefore(review)) { reasons.add("CONFIGURED_REVIEW_DUE"); if (!level.equals("HIGH")) { level="ELEVATED"; } }
        if (inspected==null) { reasons.add("NO_QUALITY_INSPECTION"); if (!level.equals("HIGH")) { level="INSUFFICIENT_DATA"; } }
        else {
            if (condition==ProductCondition.SPOILED || damaged.signum()>0 || remainingDays==0) { reasons.add("OBSERVED_DETERIORATION_OR_DAMAGE"); level="HIGH"; }
            else if (condition==ProductCondition.AT_RISK || temperature.compareTo(configured.getMinimumCelsius())<0 || temperature.compareTo(configured.getMaximumCelsius())>0) {
                reasons.add("CONDITION_OR_CONFIGURED_ENVIRONMENT_DEVIATION"); if (level.equals("LOW")) { level="ELEVATED"; }
            }
            if (maximumAgeHours>0 && inspected.plus(Duration.ofHours(maximumAgeHours)).isBefore(now)) {
                reasons.add("INSPECTION_STALE"); if (!level.equals("HIGH")) { level="INSUFFICIENT_DATA"; }
            }
        }
        return Map.of("level",level,"reasons",reasons,"assessedAt",now,"businessDate",today,
                "method","CONFIGURED_RULES_NOT_SCIENTIFICALLY_VALIDATED","stockDeducted",false);
    }
}
