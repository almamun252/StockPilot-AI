package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.api.dto.CatalogResponses.Resource;
import bd.edu.diu.stockpilot.api.dto.WithdrawalSalesRequests.*;
import bd.edu.diu.stockpilot.application.operations.WithdrawalSalesService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class WithdrawalSalesController {
    private final WithdrawalSalesService service;
    public WithdrawalSalesController(WithdrawalSalesService service) { this.service=service; }
    @PostMapping(value="/withdrawals",consumes="application/json")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Resource request(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Withdrawal body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return new Resource(service.request(p.getUserId(),body.getBatchId(),body.getQuantityKg(),key));
    }
    @GetMapping("/withdrawals/{id}")
    public Resource withdrawal(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.withdrawal(p.getUserId(),id)); }
    @GetMapping("/withdrawals/{id}/billing-preview")
    public Resource preview(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.preview(p.getUserId(),id)); }
    @PostMapping("/withdrawals/{id}/approve")
    public Resource approve(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.decide(p.getUserId(),id,"APPROVE",null,key)); }
    @PostMapping(value="/withdrawals/{id}/reject",consumes="application/json")
    public Resource reject(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Decision body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.decide(p.getUserId(),id,"REJECT",body.getReason(),key)); }
    @PostMapping("/withdrawals/{id}/cancel")
    public Resource cancel(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.decide(p.getUserId(),id,"CANCEL",null,key)); }
    @PostMapping(value="/withdrawals/{id}/release",consumes="application/json")
    public Resource release(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Release body,@RequestHeader(value="If-Match",required=false) String match,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.release(p.getUserId(),id,body.getQuantityKg(),match,key,false)); }
    @PostMapping(value="/withdrawals/{id}/direct-sale",consumes="application/json")
    public Resource direct(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Release body,@RequestHeader(value="If-Match",required=false) String match,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.release(p.getUserId(),id,body.getQuantityKg(),match,key,true)); }
    @PostMapping(value="/withdrawals/{id}/sale-intents",consumes="application/json")
    public Resource intent(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Intent body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.intent(p.getUserId(),id,body.getRevenueBdt(),body.getTransportBdt(),body.getOtherCostBdt(),body.getBuyerReference(),key)); }
    @GetMapping("/sale-intents/{id}")
    public Resource intent(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.intentView(p.getUserId(),id)); }
    @PostMapping("/sale-intents/{id}/cancel")
    public Resource cancelIntent(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.cancelIntent(p.getUserId(),id,key)); }
    @GetMapping("/releases/{id}")
    public Resource release(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.release(p.getUserId(),id)); }
    @PostMapping(value="/sales",consumes="application/json")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Resource sale(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Sale body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.sell(p.getUserId(),body.getReleaseId(),body.getQuantityKg(),body.getRevenueBdt(),body.getTransportBdt(),body.getOtherCostBdt(),body.getSoldAt(),body.getBuyerReference(),key)); }
    @GetMapping("/sales/{id}")
    public Resource sale(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.sale(p.getUserId(),id)); }
    @GetMapping({"/withdrawals","/releases","/sales"})
    public List<Map<String,Object>> history(@AuthenticationPrincipal AccountPrincipal p,jakarta.servlet.http.HttpServletRequest request,@RequestParam(required=false) String warehouseId,@RequestParam(required=false) String batchId,@RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        String path=request.getRequestURI(); return service.list(p.getUserId(),path.substring(path.lastIndexOf('/')+1),warehouseId,batchId,status,page,size);
    }
    @GetMapping("/sales-summary")
    public Resource summary(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String warehouseId) { return new Resource(service.summary(p.getUserId(),warehouseId)); }
}
