package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.api.dto.CatalogResponses.Resource;
import bd.edu.diu.stockpilot.application.advisor.MarketAdvisorService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.*;
@RestController
@RequestMapping("/api/v1")
public class AdvisorController {
    private final MarketAdvisorService service;
    public AdvisorController(MarketAdvisorService service) { this.service=service; }
    @GetMapping("/ai/availability")
    public Resource availability(@AuthenticationPrincipal AccountPrincipal p) { return new Resource(service.availability(p.getUserId())); }
    @PostMapping(value="/batches/{id}/recommendations",consumes="application/json")
    public Resource generate(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody AdvisorRequest body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.generate(p.getUserId(),id,body,key)); }
    @GetMapping("/batches/{id}/recommendations/latest")
    public Resource latest(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.latest(p.getUserId(),id)); }
    @GetMapping("/batches/{id}/recommendations")
    public List<Map<String,Object>> history(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.history(p.getUserId(),id,page,size); }
    @GetMapping("/recommendations/{id}")
    public Resource detail(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.detail(p.getUserId(),id)); }
    @GetMapping("/recommendations/{id}/context")
    public Resource context(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.context(p.getUserId(),id)); }
}
