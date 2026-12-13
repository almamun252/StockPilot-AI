package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.api.dto.CatalogResponses.Resource;
import bd.edu.diu.stockpilot.api.dto.StorageOperationsRequests.*;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.application.inventory.BookingService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import java.time.*;
import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class StorageOperationsController {
    private final BillingApplicationService billing;
    private final QualityMonitoringService quality;
    private final Clock clock;
    private final BookingService bookings;
    public StorageOperationsController(BillingApplicationService billing,QualityMonitoringService quality,Clock clock,BookingService bookings) {
        this.billing=billing; this.quality=quality; this.clock=clock; this.bookings=bookings;
    }
    @GetMapping("/batches/{id}/charge-estimate")
    public Resource estimate(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestParam(required=false) Instant asOf) {
        return new Resource(billing.estimate(p.getUserId(),id,asOf==null ? clock.instant() : asOf));
    }
    @GetMapping("/billing-preview")
    public List<Map<String,Object>> preview(@AuthenticationPrincipal AccountPrincipal p,@RequestParam String warehouseId,@RequestParam Instant cutoff) {
        return billing.preview(p.getUserId(),warehouseId,cutoff);
    }
    @PostMapping(value="/billing-runs",consumes="application/json")
    public ResponseEntity<List<Map<String,Object>>> generate(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Run body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return ResponseEntity.status(201).body(billing.generate(p.getUserId(),body.getWarehouseId(),body.getCutoff(),key));
    }
    @PostMapping(value="/invoices",consumes="application/json")
    public ResponseEntity<Resource> draft(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Draft body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        var invoice=billing.draft(p.getUserId(),body.getOwnerId(),body.getWarehouseId(),key);
        return ResponseEntity.created(URI.create("/api/v1/invoices/"+invoice.get("id"))).body(new Resource(invoice));
    }
    @GetMapping("/invoices")
    public List<Map<String,Object>> invoices(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String warehouseId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return billing.invoices(p.getUserId(),warehouseId,page,size);
    }
    @GetMapping({"/invoices/{id}","/invoices/{id}/preview","/invoices/{id}/history"})
    public Resource invoice(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(billing.invoice(p.getUserId(),id)); }
    @GetMapping("/invoices/{id}/items")
    public Object items(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return billing.invoice(p.getUserId(),id).get("items"); }
    @GetMapping("/invoices/{id}/payments")
    public Object payments(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return billing.invoice(p.getUserId(),id).get("payments"); }
    @PostMapping(value="/invoices/{id}/items",consumes="application/json")
    public Resource handling(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Handling body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new Resource(billing.addHandling(p.getUserId(),id,body.getDescription(),body.getHandlingAmountBdt(),key));
    }
    @PostMapping("/invoices/{id}/issue")
    public Resource issue(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new Resource(billing.issue(p.getUserId(),id,key));
    }
    @PostMapping(value="/invoices/{id}/payments",consumes="application/json")
    public Resource pay(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Payment body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new Resource(billing.pay(p.getUserId(),id,body.getAmountBdt(),body.getReceiptReference(),key));
    }
    @GetMapping("/financial-summary")
    public Resource summary(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String warehouseId) {
        return new Resource(billing.summary(p.getUserId(),warehouseId));
    }
    @PostMapping(value="/batches/{id}/quality-inspections",consumes="application/json")
    public Resource inspect(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Quality body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new Resource(quality.inspect(p.getUserId(),id,body.getCondition(),body.getTemperatureCelsius(),body.getRemainingShelfDays(),
                body.getObservedDamagedKg(),body.getReviewOn(),body.getNotes(),key));
    }
    @GetMapping("/batches/{id}/quality-inspections")
    public List<Map<String,Object>> quality(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return quality.history(p.getUserId(),id); }
    @GetMapping("/batches/{id}/risk")
    public Resource risk(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(quality.risk(p.getUserId(),id)); }
    @PostMapping("/batches/{id}/monitoring-check")
    public Resource check(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new Resource(quality.check(p.getUserId(),id,key));
    }
    @GetMapping("/notifications")
    public Resource notifications(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(defaultValue="false") boolean unread,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        bookings.refreshReminders(p.getUserId());
        return new Resource(quality.notifications(p.getUserId(),unread,page,size));
    }
    @GetMapping("/notifications/unread-count")
    public Resource unread(@AuthenticationPrincipal AccountPrincipal p) {
        bookings.refreshReminders(p.getUserId());
        return new Resource(Map.of("unreadCount",quality.notifications(p.getUserId(),true,0,1).get("unreadCount")));
    }
    @PostMapping("/notifications/{id}/read")
    public ResponseEntity<Void> read(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        quality.markRead(p.getUserId(),id,key); return ResponseEntity.noContent().build();
    }
}
