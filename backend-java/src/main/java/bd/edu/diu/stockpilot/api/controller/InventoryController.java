package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.api.dto.CatalogResponses.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogPage;
import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.application.inventory.InventoryData.*;
import bd.edu.diu.stockpilot.repository.InventoryRepository;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import java.net.URI;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class InventoryController {
    private final IntakeService service;
    private final InventoryRepository inventory;
    public InventoryController(IntakeService service,InventoryRepository inventory) { this.service=service; this.inventory=inventory; }
    private Resource batchResponse(String actorId,Batch b) {
        Request r=service.request(actorId,b.getRequestId());
        return InventoryResponses.batch(b,r,inventory.inspection(b.getInspectionId()),service.snapshot(actorId,b));
    }
    @PostMapping(value="/storage-requests",consumes="application/json")
    public ResponseEntity<Resource> submit(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody IntakeRequests.Request body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        Request r=service.submit(p.getUserId(),body.getProductId(),body.getWarehouseId(),body.getQuantityKg(),body.getHarvestOn(),
                Boolean.TRUE.equals(body.getOwnProduce()),body.getSupplierLotReference(),body.getPreferredStorageType(),
                body.getEstimatedInitialCostBdt(),body.getIntendedStorageDays(),body.getNotes(),key);
        return ResponseEntity.created(URI.create("/api/v1/storage-requests/"+r.getId())).body(InventoryResponses.request(r));
    }
    @GetMapping("/storage-requests/{id}")
    public Resource request(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return InventoryResponses.request(service.request(p.getUserId(),id)); }
    @GetMapping("/storage-requests")
    public Page requests(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String ownerId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) String productId,@RequestParam(required=false) String status,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        CatalogPage<Request> result=service.requests(p.getUserId(),new InventoryFilter(ownerId,warehouseId,productId,null,status,q,from,to,page,size));
        List<Resource> items=new ArrayList<>(); for (Request r:result.getItems()) { items.add(InventoryResponses.request(r)); }
        return new Page(result,items);
    }
    @PostMapping(value="/storage-requests/{id}/inspections",consumes="application/json")
    public ResponseEntity<Resource> inspect(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody IntakeRequests.Inspection body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        Inspection result=service.inspect(p.getUserId(),id,body.getReceivedKg(),body.getCondition(),body.getAccepted(),body.getTemperatureCelsius(),body.getNotes(),body.getPackagingCondition(),key);
        return ResponseEntity.created(URI.create("/api/v1/storage-requests/"+id+"/inspections")).body(InventoryResponses.inspection(result));
    }
    @GetMapping("/storage-requests/{id}/inspections")
    public List<Map<String,Object>> inspections(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return service.inspections(p.getUserId(),id); }
    @GetMapping("/storage-requests/{id}/history")
    public List<Map<String,Object>> history(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return service.events(p.getUserId(),id); }
    @PostMapping(value="/storage-requests/{id}/decision",consumes="application/json")
    public Resource decision(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody IntakeRequests.Decision body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return InventoryResponses.request(service.decision(p.getUserId(),id,body.getApprove(),body.getReason(),key));
    }
    @PostMapping(value="/storage-requests/{id}/cancel",consumes="application/json")
    public Resource cancel(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody IntakeRequests.Cancellation body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return InventoryResponses.request(service.cancel(p.getUserId(),id,body.getReason(),key));
    }
    @GetMapping("/storage-requests/{id}/allocations")
    public Resource allocations(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.allocations(p.getUserId(),id)); }
    @PostMapping(value="/deposits",consumes="application/json")
    public ResponseEntity<Resource> deposit(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody IntakeRequests.Deposit body,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        Batch b=service.completeDeposit(p.getUserId(),body.getRequestId(),body.getUnitId(),body.getAcceptedKg(),body.getInitialCostBdt(),body.getExpiresOn(),key);
        return ResponseEntity.created(URI.create("/api/v1/deposits/"+b.getDepositId())).body(batchResponse(p.getUserId(),b));
    }
    @GetMapping("/deposits/{id}")
    public Resource deposit(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return batchResponse(p.getUserId(),service.deposit(p.getUserId(),id)); }
    @GetMapping("/batches/{id}")
    public Resource batch(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return batchResponse(p.getUserId(),service.batch(p.getUserId(),id)); }
    @GetMapping("/batches")
    public Page batches(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String ownerId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) String productId,@RequestParam(required=false) String unitId,
            @RequestParam(required=false) String status,@RequestParam(defaultValue="") String q,
            @RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        CatalogPage<Batch> result=service.batches(p.getUserId(),new InventoryFilter(ownerId,warehouseId,productId,unitId,status,q,from,to,page,size));
        List<Resource> items=new ArrayList<>(); for (Batch b:result.getItems()) { items.add(batchResponse(p.getUserId(),b)); }
        return new Page(result,items);
    }
    @GetMapping("/inventory/summary")
    public List<Map<String,Object>> summary(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(defaultValue="total") String group,
            @RequestParam(required=false) String ownerId,@RequestParam(required=false) String warehouseId,@RequestParam(required=false) String productId,
            @RequestParam(required=false) String unitId,@RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return service.summaries(p.getUserId(),new InventoryFilter(ownerId,warehouseId,productId,unitId,status,"",null,null,page,size),group);
    }
    @GetMapping("/stock-movements")
    public Page movements(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String ownerId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) String productId,@RequestParam(required=false) String unitId,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        CatalogPage<Map<String,Object>> result=service.movements(p.getUserId(),new InventoryFilter(ownerId,warehouseId,productId,unitId,null,q,from,to,page,size));
        List<Resource> items=new ArrayList<>(); for (Map<String,Object> m:result.getItems()) { items.add(new Resource(m)); } return new Page(result,items);
    }
    @GetMapping("/stock-movements/{id}")
    public Resource movement(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.movement(p.getUserId(),id)); }
    @GetMapping("/batches/{id}/movements")
    public Page batchMovements(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        service.batch(p.getUserId(),id); return movements(p,null,null,null,null,id,null,null,page,size);
    }
    @GetMapping("/warehouses/{id}/inventory")
    public Page warehouseInventory(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        service.warehouseScope(p.getUserId(),id); return batches(p,null,id,null,null,null,"",null,null,page,size);
    }
    @GetMapping("/storage-units/{id}/inventory")
    public Page unitInventory(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        service.unitScope(p.getUserId(),id); return batches(p,null,null,null,id,null,"",null,null,page,size);
    }
}
