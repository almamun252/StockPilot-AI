package bd.edu.diu.stockpilot.application.operations;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.*;
import java.time.*;
import java.util.*;

public final class QualityMonitoringService {
    private final StorageOperationsRepository repository;
    private final CatalogRepository catalog;
    private final AccountService accounts;
    private final IntakeService intake;
    private final BatchDomainLoader loader;
    private final RecordedOperations operations;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final QualityRiskPolicy policy;
    public QualityMonitoringService(StorageOperationsRepository repository,CatalogRepository catalog,AccountService accounts,IntakeService intake,
            BatchDomainLoader loader,RecordedOperations operations,TransactionTemplate transactions,Clock clock,QualityRiskPolicy policy) {
        this.repository=repository; this.catalog=catalog; this.accounts=accounts; this.intake=intake; this.loader=loader;
        this.operations=operations; this.transactions=transactions; this.clock=clock; this.policy=policy;
    }
    private User inspector(String actor,String batch) {
        var b=intake.batch(actor,Checks.id(batch)); var request=intake.request(actor,b.getRequestId()); User user=accounts.requireActive(actor).getUser();
        if (!user.canPerform(Operation.INSPECT) || !catalog.assigned(request.getWarehouseId(),actor)) { throw new AccountException(AccountException.Kind.FORBIDDEN,"Assigned inspector required"); }
        return user;
    }
    private Map<String,Object> assessment(String actor,String batchId) {
        var b=intake.batch(actor,batchId); var r=intake.request(actor,b.getRequestId()); List<Map<String,Object>> rows=repository.quality(batchId);
        Map<String,Object> q=rows.isEmpty() ? null : rows.get(0);
        return policy.assess(b.getExpiresOn(),q==null || q.get("review_on")==null ? null : LocalDate.parse(q.get("review_on").toString()),
                q==null ? null : Instant.parse(q.get("inspected_at").toString()),q==null ? null : ProductCondition.valueOf(q.get("condition").toString()),
                q==null ? null : BigDecimal.valueOf(((Number)q.get("temperature_centi_c")).longValue(),2),
                q==null ? null : BigDecimal.valueOf(((Number)q.get("observed_damaged_grams")).longValue(),3),
                q==null ? null : ((Number)q.get("remaining_shelf_days")).intValue(),catalog.product(r.getProductId()).getDomain().getRequirements(),clock.instant());
    }
    public Map<String,Object> risk(String actor,String batch) { return transactions.execute(s->assessment(actor,batch)); }
    public List<Map<String,Object>> history(String actor,String batch) {
        return transactions.execute(s->{
            intake.batch(actor,Checks.id(batch)); List<Map<String,Object>> out=new ArrayList<>();
            for (Map<String,Object> q:repository.quality(batch)) {
                Map<String,Object> row=new LinkedHashMap<>();
                row.put("id",q.get("id")); row.put("batchId",q.get("batch_id")); row.put("inspectorId",q.get("inspector_id")); row.put("inspectedAt",q.get("inspected_at"));
                row.put("condition",q.get("condition")); row.put("temperatureCelsius",BigDecimal.valueOf(((Number)q.get("temperature_centi_c")).longValue(),2).toPlainString());
                row.put("observedDamagedKg",BigDecimal.valueOf(((Number)q.get("observed_damaged_grams")).longValue(),3).toPlainString());
                row.put("remainingShelfDays",q.get("remaining_shelf_days")); row.put("reviewOn",q.get("review_on")); row.put("notes",q.get("notes")); out.add(row);
            }
            return out;
        });
    }
    public Map<String,Object> inspect(String actor,String batch,ProductCondition condition,BigDecimal temperature,int remainingDays,
            BigDecimal damaged,LocalDate review,String notes,String key) {
        operations.execute(actor,"P07_QUALITY",key,()->inspector(actor,batch),()->{
            StorageBatch model=loader.batch(batch).getBatch(); User user=inspector(actor,batch);
            model.getWarehouse().assignStaff(user);
            BigDecimal observed=Objects.requireNonNull(damaged).setScale(3,RoundingMode.UNNECESSARY);
            if (observed.signum()<0 || observed.compareTo(model.getRemainingKg())>0) { throw new IllegalArgumentException("Observed damage must be within remaining quantity"); }
            List<Map<String,Object>> previous=repository.quality(batch);
            if (!previous.isEmpty() && Instant.parse(previous.get(0).get("inspected_at").toString()).isAfter(clock.instant())) { throw new IllegalArgumentException("Inspection time moved backwards"); }
            QualityInspection q=new QualityInspection(model,user,condition,temperature,remainingDays,clock.instant(),notes);
            model.recordQuality(q); // Observation changes no quantity, occupancy, movement or billing segment.
            repository.saveQuality(q,observed,review); notifyAssessment(actor,batch);
            return batch;
        },batch,condition,temperature,remainingDays,damaged,review,notes);
        return risk(actor,batch);
    }
    private void notifyAssessment(String actor,String batch) {
        Map<String,Object> risk=assessment(actor,batch); var b=intake.batch(actor,batch); var request=intake.request(actor,b.getRequestId());
        List<Map<String,Object>> inspections=repository.quality(batch);
        String evidence=inspections.isEmpty() ? "none" : inspections.get(0).get("id").toString();
        Set<String> recipients=new HashSet<>(repository.operators(request.getWarehouseId())); recipients.add(request.getOwnerId());
        @SuppressWarnings("unchecked") List<String> reasons=(List<String>)risk.get("reasons");
        List<String> events=new ArrayList<>();
        if (reasons.contains("NO_QUALITY_INSPECTION") || reasons.contains("INSPECTION_STALE")) { events.add("INSPECTION_REQUIRED"); }
        if (reasons.contains("OBSERVED_DETERIORATION_OR_DAMAGE") || reasons.contains("CONDITION_OR_CONFIGURED_ENVIRONMENT_DEVIATION")) { events.add("QUALITY_DETERIORATION"); }
        if (reasons.stream().anyMatch(reason->reason.contains("EXPIRY") || reason.contains("REVIEW"))) { events.add("EXPIRY_OR_REVIEW_WARNING"); }
        if ("HIGH".equals(risk.get("level"))) { events.add("HIGH_STORAGE_RISK"); }
        for (String recipient:recipients) {
            for (String event:events) { repository.notifyOnce(recipient,batch,"QUALITY",event,batch,event+":"+batch+":"+evidence,
                    "Configured storage monitoring: "+event+"; assessment is not scientifically validated",clock.instant()); }
        }
    }
    public Map<String,Object> check(String actor,String batch,String key) {
        operations.execute(actor,"P07_MONITORING_CHECK",key,()->inspector(actor,batch),()->{ notifyAssessment(actor,batch); return batch; },batch);
        return risk(actor,batch);
    }
    public Map<String,Object> notifications(String actor,boolean unread,int page,int size) {
        accounts.requireActive(actor); BillingApplicationService.page(page,size);
        return transactions.execute(s->Map.of("items",repository.notifications(actor,unread,page,size),"page",page,"size",size,"unreadCount",repository.unreadCount(actor)));
    }
    public void markRead(String actor,String notification,String key) {
        operations.execute(actor,"P07_NOTIFICATION_READ",key,()->{ accounts.requireActive(actor); repository.markRead(actor,Checks.id(notification),clock.instant()); },
                ()->notification,notification);
    }
}
