package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.application.owned.*;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;
/** HTTP translation only; services enforce current ownership and atomic operations. */
@RestController
@RequestMapping("/api/v1/v3")
public final class OwnedStorageController {
    private final OwnedInventoryService inventory;
    private final WarehouseBusinessService business;
    private final OwnedAnalysisService analysis;
    private final ProductCareService care;
    private final OwnedAlertsService alerts;
    public OwnedStorageController(OwnedInventoryService inventory,WarehouseBusinessService business,OwnedAnalysisService analysis,ProductCareService care,OwnedAlertsService alerts) {
        this.inventory=inventory;
        this.business=business;
        this.analysis=analysis;
        this.care=care;
        this.alerts=alerts;
    }
    @GetMapping("/workspace") public Map<String,Object> workspace(@AuthenticationPrincipal AccountPrincipal actor) {
        return inventory.workspace(actor.getUserId());
    }
    @GetMapping("/owned-units") public List<Map<String,Object>> units(@AuthenticationPrincipal AccountPrincipal actor) {
        List<Map<String,Object>> units=new ArrayList<>();
        @SuppressWarnings("unchecked") var warehouses=(List<Map<String,Object>>)inventory.workspace(actor.getUserId()).get("warehouses");
        for(var warehouse:warehouses) {
            @SuppressWarnings("unchecked") var rows=(List<Map<String,Object>>)business.summary(actor.getUserId(),warehouse.get("id").toString()).get("units");
            units.addAll(rows);
        }
        return units;
    }
    @PostMapping("/stocks/{id}/cost-attestation") public Map<String,Object> attest(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.attestCosts(actor.getUserId(),id,body,key);
    }
    @GetMapping("/locations") public List<Map<String,Object>> locations(@AuthenticationPrincipal AccountPrincipal actor) {
        return inventory.locations(actor.getUserId());
    }
    @PostMapping("/locations") public Map<String,Object> location(@AuthenticationPrincipal AccountPrincipal actor,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.saveLocation(actor.getUserId(),null,body,key);
    }
    @PutMapping("/locations/{id}") public Map<String,Object> location(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.saveLocation(actor.getUserId(),id,body,key);
    }
    @GetMapping("/product-summary") public Map<String,Object> productsSummary(@AuthenticationPrincipal AccountPrincipal actor) {
        return inventory.productSummary(actor.getUserId());
    }
    @GetMapping("/stocks") public List<Map<String,Object>> stocks(@AuthenticationPrincipal AccountPrincipal actor,@RequestParam(defaultValue="0") int page) {
        return inventory.stocks(actor.getUserId(),page);
    }
    @PostMapping("/stocks") public Map<String,Object> register(@AuthenticationPrincipal AccountPrincipal actor,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.register(actor.getUserId(),body,key);
    }
    @GetMapping("/stocks/{id}") public Map<String,Object> stock(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id) {
        return inventory.detail(actor.getUserId(),id);
    }
    @PostMapping("/stocks/{id}/conditions") public Map<String,Object> condition(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.condition(actor.getUserId(),id,body,key);
    }
    @PostMapping("/stocks/{id}/expenses") public Map<String,Object> expense(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.expense(actor.getUserId(),id,body,key);
    }
    @PostMapping("/stocks/{id}/sales") public Map<String,Object> sale(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return inventory.sell(actor.getUserId(),id,body,key);
    }
    @PostMapping("/stocks/{id}/projection") public Map<String,Object> projection(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return analysis.project(actor.getUserId(),id,body,key);
    }
    @PostMapping("/stocks/{id}/market-comparison") public Map<String,Object> markets(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return analysis.compareMarkets(actor.getUserId(),id,body,key);
    }
    @PostMapping("/storage-comparison") public Map<String,Object> storage(@AuthenticationPrincipal AccountPrincipal actor,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return analysis.compareStorage(actor.getUserId(),body,key);
    }
    @PostMapping("/warehouses/{id}/ownership") public Map<String,Object> ownership(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return business.grant(actor.getUserId(),id,body,key);
    }
    @GetMapping("/warehouses/{id}/business") public Map<String,Object> business(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id) {
        return business.summary(actor.getUserId(),id);
    }
    @PostMapping("/warehouses/{id}/expenses") public Map<String,Object> warehouseExpense(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return business.expense(actor.getUserId(),id,body,key);
    }
    @GetMapping("/guidance/{type}/{id}") public List<Map<String,Object>> history(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String type,@PathVariable String id) {
        return care.history(actor.getUserId(),type,id);
    }
    @PostMapping("/guidance/{type}/{id}") public Map<String,Object> guidance(@AuthenticationPrincipal AccountPrincipal actor,@PathVariable String type,@PathVariable String id,@RequestBody Map<String,Object> body,@RequestHeader("Idempotency-Key") String key) {
        return care.generate(actor.getUserId(),type,id,body,key);
    }
    @PostMapping("/alerts/evaluate") public List<Map<String,Object>> evaluate(@AuthenticationPrincipal AccountPrincipal actor) {
        return alerts.evaluate(actor.getUserId());
    }
}
