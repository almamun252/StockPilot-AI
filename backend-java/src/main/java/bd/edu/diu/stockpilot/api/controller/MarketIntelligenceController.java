package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.application.market.MarketIntelligenceService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import bd.edu.diu.stockpilot.service.market.*;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/v5")
public final class MarketIntelligenceController {
  private final MarketPriceReportingService reporting;
  private final MarketIntelligenceService catalog;

  public MarketIntelligenceController(
      MarketPriceReportingService reporting, MarketIntelligenceService catalog) {
    this.reporting = reporting;
    this.catalog = catalog;
  }

  @GetMapping("/catalog/{kind}")
  public Map<String, Object> list(
      @AuthenticationPrincipal AccountPrincipal actor,
      @PathVariable String kind,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "100") int size) {
    return catalog.list(actor.getUserId(), kind, q, page, size);
  }

  @GetMapping("/catalog/{kind}/{id}")
  public Map<String, Object> get(
      @AuthenticationPrincipal AccountPrincipal actor,
      @PathVariable String kind,
      @PathVariable String id) {
    return catalog.get(actor.getUserId(), kind, id);
  }

  @RequestMapping(
      value = {"/catalog/{kind}", "/catalog/{kind}/{id}"},
      method = {RequestMethod.POST, RequestMethod.PUT})
  public Map<String, Object> save(
      @AuthenticationPrincipal AccountPrincipal actor,
      @PathVariable String kind,
      @PathVariable(required = false) String id,
      @RequestBody Map<String, Object> input,
      @RequestHeader("Idempotency-Key") String key) {
    return catalog.save(actor.getUserId(), kind, id, input, key);
  }

  @GetMapping("/previous")
  public List<Map<String, Object>> previous(
      @AuthenticationPrincipal AccountPrincipal actor,
      @RequestParam String marketId,
      @RequestParam String observedOn) {
    return reporting.previousPrices(actor.getUserId(), marketId, observedOn);
  }

  @GetMapping("/reporting")
  public Map<String, Object> dashboard(@AuthenticationPrincipal AccountPrincipal actor) {
    return reporting.dashboard(actor.getUserId());
  }

  @PostMapping("/assignments")
  public Map<String, Object> assign(
      @AuthenticationPrincipal AccountPrincipal actor,
      @RequestBody Map<String, Object> input,
      @RequestHeader("Idempotency-Key") String key) {
    return reporting.assign(actor.getUserId(), input, key);
  }

  @GetMapping("/report-page")
  public List<Map<String, Object>> reportPage(
      @AuthenticationPrincipal AccountPrincipal actor, @RequestParam(defaultValue = "0") int page) {
    return reporting.reportPage(actor.getUserId(), page);
  }

  @PostMapping("/reports/discard/{id}")
  public Map<String, Object> discardDraft(
      @AuthenticationPrincipal AccountPrincipal actor, @PathVariable String id) {
    return reporting.discardDraft(actor.getUserId(), id);
  }

  @PostMapping("/reports/{action}")
  public Map<String, Object> submit(
      @AuthenticationPrincipal AccountPrincipal actor,
      @PathVariable String action,
      @RequestBody Map<String, Object> input,
      @RequestHeader("Idempotency-Key") String key) {
    if ("preview".equals(action)) return reporting.preview(actor.getUserId(), input);
    if (!Set.of("publish", "draft").contains(action))
      throw new IllegalArgumentException("Unknown reporting action");
    return reporting.submit(actor.getUserId(), input, key, action.equals("publish"));
  }

  @PostMapping("/review/{id}")
  public Map<String, Object> review(
      @AuthenticationPrincipal AccountPrincipal actor,
      @PathVariable String id,
      @RequestBody Map<String, Object> input,
      @RequestHeader("Idempotency-Key") String key) {
    return reporting.review(actor.getUserId(), id, input, key);
  }

  @GetMapping("/report-detail/{id}")
  public Map<String, Object> reportDetail(
      @AuthenticationPrincipal AccountPrincipal actor, @PathVariable String id) {
    return reporting.reportDetail(actor.getUserId(), id);
  }

  @GetMapping("/history/{id}")
  public List<Map<String, Object>> history(
      @AuthenticationPrincipal AccountPrincipal actor, @PathVariable String id) {
    return reporting.history(actor.getUserId(), id);
  }

  @ExceptionHandler(MarketReportingException.class)
  public ResponseEntity<Map<String, Object>> failure(MarketReportingException error) {
    return ResponseEntity.status(error.getStatus())
        .body(Map.of("code", "MARKET_REPORTING", "message", error.getMessage()));
  }
}
