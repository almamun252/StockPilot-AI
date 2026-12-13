package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.application.inventory.ProductOverviewService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/v10/product-overview")
public final class ProductOverviewController {
  private final ProductOverviewService products;

  public ProductOverviewController(ProductOverviewService products) {
    this.products = products;
  }

  @GetMapping("/summary")
  public Map<String, Object> summary(@AuthenticationPrincipal AccountPrincipal user) {
    return products.summary(user.getUserId());
  }

  @GetMapping("/{context}/{id}")
  public Map<String, Object> overview(
      @AuthenticationPrincipal AccountPrincipal user,
      @PathVariable String context,
      @PathVariable String id,
      @RequestParam(required = false) String marketId) {
    return products.overview(user.getUserId(), context, id, marketId);
  }
}
