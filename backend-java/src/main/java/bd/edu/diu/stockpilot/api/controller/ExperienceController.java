package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.application.experience.ExperienceService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/v4")
public final class ExperienceController {
  private final ExperienceService service;

  public ExperienceController(ExperienceService service) {
    this.service = service;
  }

  @GetMapping("/market-prices")
  public Map<String, Object> prices(
      @AuthenticationPrincipal AccountPrincipal actor,
      @RequestParam String marketId,
      @RequestParam(defaultValue = "WHOLESALE") String priceType,
      @RequestParam(defaultValue = "ACTUAL") String provenance) {
    return service.marketPrices(actor.getUserId(), marketId, priceType, provenance);
  }

  @GetMapping("/accounts")
  public Map<String, Object> accounts(
      @AuthenticationPrincipal AccountPrincipal actor,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return service.accounts(actor.getUserId(), from, to);
  }

  @PostMapping("/cost-preview")
  public Map<String, Object> cost(
      @AuthenticationPrincipal AccountPrincipal actor, @RequestBody Map<String, Object> body) {
    return service.cost(actor.getUserId(), body);
  }

  @PostMapping("/sale-review")
  public Map<String, Object> review(
      @AuthenticationPrincipal AccountPrincipal actor, @RequestBody Map<String, Object> body) {
    return service.review(actor.getUserId(), body);
  }
}
