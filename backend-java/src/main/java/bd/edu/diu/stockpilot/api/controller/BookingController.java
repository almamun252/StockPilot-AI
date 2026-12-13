package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.application.inventory.BookingService;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/v10/bookings")
public final class BookingController {
  private final BookingService bookings;

  public BookingController(BookingService bookings) {
    this.bookings = bookings;
  }

  @GetMapping("/options")
  public List<Map<String, Object>> options(
      @AuthenticationPrincipal AccountPrincipal user,
      @RequestParam String productId,
      @RequestParam String warehouseId,
      @RequestParam BigDecimal quantityKg,
      @RequestParam LocalDate arrivalOn,
      @RequestParam int durationDays) {
    return bookings.options(
        user.getUserId(), productId, warehouseId, quantityKg, arrivalOn, durationDays);
  }

  @PostMapping
  public Map<String, Object> submit(
      @AuthenticationPrincipal AccountPrincipal user,
      @RequestBody Map<String, Object> body,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return bookings.submit(user.getUserId(), body, key);
  }

  @GetMapping("/{id}")
  public Map<String, Object> detail(
      @AuthenticationPrincipal AccountPrincipal user, @PathVariable String id) {
    return bookings.detail(user.getUserId(), id);
  }

  @PostMapping("/{id}/{action}")
  public Map<String, Object> action(
      @AuthenticationPrincipal AccountPrincipal user,
      @PathVariable String id,
      @PathVariable String action,
      @RequestBody(required = false) Map<String, Object> body,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return bookings.action(user.getUserId(), id, action, body == null ? Map.of() : body, key);
  }
}
