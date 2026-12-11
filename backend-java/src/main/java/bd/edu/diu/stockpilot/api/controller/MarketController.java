package bd.edu.diu.stockpilot.api.controller;
import bd.edu.diu.stockpilot.api.dto.CatalogResponses.Resource;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.*;
import bd.edu.diu.stockpilot.application.market.*;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDate;
import java.util.*;
import java.io.IOException;

@RestController
@RequestMapping("/api/v1")
public class MarketController {
    private final MarketApplicationService service;
    private final InventoryProfitProjectionService projections;
    public MarketController(MarketApplicationService service,InventoryProfitProjectionService projections) { this.service=service; this.projections=projections; }
    @GetMapping("/markets")
    public List<Map<String,Object>> markets(@AuthenticationPrincipal AccountPrincipal p,@RequestParam(required=false) String district,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.locations(p.getUserId(),district,page,size); }
    @GetMapping("/markets/{id}")
    public Resource market(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.location(p.getUserId(),id)); }
    @PostMapping(value="/markets",consumes="application/json")
    public Resource market(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Location body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.createLocation(p.getUserId(),body,key)); }
    @PostMapping(value="/market-prices",consumes="application/json")
    public Resource observation(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Observation body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.create(p.getUserId(),body,key)); }
    @GetMapping("/market-prices/{id}")
    public Resource observation(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.observation(p.getUserId(),id)); }
    @PostMapping(value="/market-prices/{id}/retract",consumes="application/json")
    public Resource retract(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Retraction body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.retract(p.getUserId(),id,body.getReason(),key)); }
    @GetMapping("/market-prices")
    public List<Map<String,Object>> prices(@AuthenticationPrincipal AccountPrincipal p,@RequestParam String productId,@RequestParam String marketId,@RequestParam String priceType,@RequestParam DataProvenance provenance,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="false") boolean includeRetracted,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.observations(p.getUserId(),productId,marketId,priceType,provenance,from,to,includeRetracted,page,size); }
    @GetMapping("/market-analysis")
    public Resource analysis(@AuthenticationPrincipal AccountPrincipal p,@RequestParam String productId,@RequestParam String marketId,@RequestParam String priceType,@RequestParam DataProvenance provenance,@RequestParam LocalDate from,@RequestParam LocalDate to) { return new Resource(service.analysis(p.getUserId(),productId,marketId,priceType,provenance,from,to)); }
    @PostMapping(value="/market-prices/import",consumes="multipart/form-data")
    public Resource upload(@AuthenticationPrincipal AccountPrincipal p,@RequestPart("file") MultipartFile file,@RequestHeader(value="Idempotency-Key",required=false) String key) throws IOException {
        if (file.getSize()>1048576 || file.isEmpty()) { throw new IllegalArgumentException("CSV size must be1..1048576 bytes"); }
        return new Resource(service.importCsv(p.getUserId(),file.getBytes(),key));
    }
    @GetMapping("/market-prices/imports/{id}")
    public Resource imported(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.importResult(p.getUserId(),id)); }
    @PostMapping(value="/forecasts",consumes="application/json")
    public Resource forecast(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Forecast body,@RequestHeader(value="Idempotency-Key",required=false) String key) { return new Resource(service.generate(p.getUserId(),body,key)); }
    @GetMapping("/forecasts/{id}")
    public Resource forecast(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return new Resource(service.forecast(p.getUserId(),id)); }
    @GetMapping("/forecasts")
    public List<Map<String,Object>> forecasts(@AuthenticationPrincipal AccountPrincipal p,@RequestParam String productId,@RequestParam String marketId,@RequestParam String priceType,@RequestParam DataProvenance provenance,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.forecasts(p.getUserId(),productId,marketId,priceType,provenance,page,size); }
    @PostMapping(value="/forecast-evaluations",consumes="application/json")
    public Resource evaluate(@AuthenticationPrincipal AccountPrincipal p,@Valid @RequestBody Forecast body,@RequestParam LocalDate from) { return new Resource(service.evaluate(p.getUserId(),body,from)); }
    @PostMapping(value="/batches/{id}/profit-projection",consumes="application/json")
    public Resource project(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@Valid @RequestBody Projection body) { return new Resource(projections.project(p.getUserId(),id,body)); }
}
