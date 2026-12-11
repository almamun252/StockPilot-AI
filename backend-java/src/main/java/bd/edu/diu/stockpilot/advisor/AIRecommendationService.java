package bd.edu.diu.stockpilot.advisor;
import bd.edu.diu.stockpilot.domain.enums.RecommendationAction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Deterministic rules gate every provider action and render trusted bilingual explanations. */
public final class AIRecommendationService {
    public void validate(AdvisorContext context,AdvisorDecision decision) {
        if (!context.getScenarios().contains(decision.getScenarioId()) || decision.getReasons().isEmpty() || decision.getReasons().size()>6 || !context.getReasons().containsAll(decision.getReasons())) { throw new ProviderFailure("INVALID_RESPONSE"); }
        LocalDate latest=context.getToday().plusDays(1);
        @SuppressWarnings("unchecked") var scenarios=(Map<String,Map<String,Object>>)context.getFacts().get("scenarios");
        var selected=scenarios.get(decision.getScenarioId());
        if (selected!=null && selected.containsKey("targetOn")) { latest=LocalDate.parse(selected.get("targetOn").toString()); }
        if (!decision.getScenarioId().equals("NO_SALE") && context.getFacts().get("nextReviewOn")!=null) { LocalDate review=LocalDate.parse(context.getFacts().get("nextReviewOn").toString()); if (!review.isBefore(context.getToday()) && review.isBefore(latest)) { latest=review; } }
        if (decision.getReviewOn().isBefore(context.getToday()) || decision.getReviewOn().isAfter(latest)) { throw new ProviderFailure("INVALID_RESPONSE"); }
        if (!context.isSufficient() && decision.getAction()!=RecommendationAction.INSUFFICIENT_DATA && decision.getAction()!=RecommendationAction.WITHDRAW) { throw new ProviderFailure("INVALID_RESPONSE"); }
        boolean unsafe=Boolean.TRUE.equals(context.getFacts().get("saleProhibited"));
        if (unsafe && decision.getAction()!=RecommendationAction.WITHDRAW && decision.getAction()!=RecommendationAction.INSUFFICIENT_DATA) { throw new ProviderFailure("INVALID_RESPONSE"); }
        String scenario=decision.getScenarioId();
        if (decision.getReasons().contains("UNSAFE_NO_SALE") && !unsafe || decision.getReasons().contains("CURRENT_OUTCOME_BEST") && !scenario.equals("SELL_NOW")) { throw new ProviderFailure("INVALID_RESPONSE"); }
        if (decision.getReasons().contains("FUTURE_OUTCOME_AVAILABLE")) {
            if (selected==null || !selected.containsKey("potentialProfitBdt") || !scenarios.containsKey("SELL_NOW") || new BigDecimal(selected.get("potentialProfitBdt").toString()).compareTo(new BigDecimal(scenarios.get("SELL_NOW").get("potentialProfitBdt").toString()))<=0) { throw new ProviderFailure("INVALID_RESPONSE"); }
        }
        switch(decision.getAction()) {
            case SELL_NOW,SELL_URGENTLY -> { if (!scenario.equals("SELL_NOW")) { throw new ProviderFailure("INVALID_RESPONSE"); } }
            case HOLD -> { if (!scenario.startsWith("HOLD_")) { throw new ProviderFailure("INVALID_RESPONSE"); } }
            case PARTIAL_SELL -> {
                if (!scenario.startsWith("PARTIAL_") || decision.getPartialKg().signum()<=0 || decision.getPartialKg().compareTo(context.getAvailableKg())>=0 || selected==null || decision.getPartialKg().compareTo(new BigDecimal(selected.get("sellNowKg").toString()))!=0) { throw new ProviderFailure("INVALID_RESPONSE"); }
            }
            case WITHDRAW,INSUFFICIENT_DATA -> { if (!scenario.equals("NO_SALE")) { throw new ProviderFailure("INVALID_RESPONSE"); } }
        }
        if (decision.getAction()!=RecommendationAction.PARTIAL_SELL && decision.getPartialKg().signum()!=0) { throw new ProviderFailure("INVALID_RESPONSE"); }
        if (decision.getAction()==RecommendationAction.SELL_URGENTLY && !context.getReasons().contains("QUALITY_REVIEW_SOON")) { throw new ProviderFailure("INVALID_RESPONSE"); }
    }
    public AdvisorDecision local(AdvisorContext context) {
        boolean unsafe=Boolean.TRUE.equals(context.getFacts().get("saleProhibited"));
        if (!context.isSufficient() || unsafe) { return new AdvisorDecision(unsafe ? RecommendationAction.WITHDRAW : RecommendationAction.INSUFFICIENT_DATA,"NO_SALE",context.getToday(),BigDecimal.ZERO,List.of(unsafe ? "UNSAFE_NO_SALE" : "DATA_LIMITATIONS")); }
        @SuppressWarnings("unchecked") var scenarios=(Map<String,Map<String,Object>>)context.getFacts().get("scenarios");
        String best="SELL_NOW"; BigDecimal profit=new BigDecimal(scenarios.get(best).get("potentialProfitBdt").toString());
        for (var entry:scenarios.entrySet()) {
            if (entry.getKey().equals("NO_SALE")) { continue; }
            BigDecimal candidate=new BigDecimal(entry.getValue().get("potentialProfitBdt").toString());
            if (candidate.compareTo(profit)>0) { profit=candidate; best=entry.getKey(); }
        }
        RecommendationAction action=best.startsWith("PARTIAL_") ? RecommendationAction.PARTIAL_SELL : best.startsWith("HOLD_") ? RecommendationAction.HOLD : RecommendationAction.SELL_NOW;
        var selected=scenarios.get(best); LocalDate target=LocalDate.parse(selected.get("targetOn").toString());
        if (context.getFacts().get("nextReviewOn")!=null) { LocalDate review=LocalDate.parse(context.getFacts().get("nextReviewOn").toString()); if (review.isBefore(target)) { target=review; } }
        return new AdvisorDecision(action,best,target,action==RecommendationAction.PARTIAL_SELL ? new BigDecimal(selected.get("sellNowKg").toString()) : BigDecimal.ZERO,List.of(best.equals("SELL_NOW") ? "CURRENT_OUTCOME_BEST" : "FUTURE_OUTCOME_AVAILABLE","MARKET_UNCERTAINTY","STORAGE_COSTS"));
    }
    public String explain(AdvisorDecision decision,String language) {
        List<String> text=new ArrayList<>();
        for (String code:decision.getReasons()) { text.add(sentence(code,language.equals("bn"))); }
        return String.join(" ",text);
    }
    private String sentence(String code,boolean bn) {
        return switch(code) {
            case "CURRENT_OUTCOME_BEST" -> bn ? "অনুমোদিত হিসাব অনুযায়ী বর্তমান বিক্রয় পরিস্থিতি বেশি উপযোগী।" : "The current-sale scenario has the strongest calculated outcome among the available scenarios.";
            case "FUTURE_OUTCOME_AVAILABLE" -> bn ? "ভবিষ্যৎ পরিস্থিতিতে সম্ভাব্য লাভ বেশি হতে পারে, তবে তা নিশ্চিত নয়।" : "An available future scenario may improve potential profit, but its outcome is uncertain.";
            case "STORAGE_COSTS" -> bn ? "অতিরিক্ত সংরক্ষণ ব্যয় জাভার হিসাবে অন্তর্ভুক্ত আছে।" : "Java calculations include the applicable storage expenses.";
            case "QUALITY_REVIEW_SOON" -> bn ? "পণ্যের মান আবার পর্যালোচনা করা প্রয়োজন।" : "Review product condition soon; configured shelf-life information needs attention.";
            case "UNSAFE_NO_SALE" -> bn ? "অনিরাপদ বা নষ্ট পণ্য বিক্রি করবেন না। অনুমোদিত প্রক্রিয়ায় গুদাম কর্তৃপক্ষের পর্যালোচনা নিন।" : "Do not sell unsafe or spoiled goods. Request an authorized warehouse review before any withdrawal.";
            case "DATA_LIMITATIONS" -> bn ? "নির্ভরযোগ্য সিদ্ধান্তের জন্য তথ্য বা খরচের বিবরণ অপর্যাপ্ত।" : "Data, quality evidence or applicable costs are insufficient for actionable sale advice.";
            default -> bn ? "বাজার ও পূর্বাভাস অনিশ্চিত; ভবিষ্যৎ মূল্য বা লাভ নিশ্চিত নয়।" : "Market observations and forecasts remain uncertain; future prices and profits are not guaranteed.";
        };
    }
}
