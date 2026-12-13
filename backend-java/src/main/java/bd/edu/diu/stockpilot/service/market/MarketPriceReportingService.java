package bd.edu.diu.stockpilot.service.market;

import bd.edu.diu.stockpilot.repository.MarketReportingRepository;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;

/**
 * Coordinates reporting and review. Current role/assignment checks run inside every transaction.
 */
public final class MarketPriceReportingService {
  private final MarketReportingRepository repository;
  private final Clock clock;
  private final boolean demo;
  private final MarketPriceValidationService validation;

  public MarketPriceReportingService(
      MarketReportingRepository repository, Clock clock, boolean demo, BigDecimal threshold) {
    this.repository = repository;
    this.clock = clock;
    this.demo = demo;
    validation = new MarketPriceValidationService(threshold);
  }

  public LocalDate today() {
    return clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate();
  }

  private String now() {
    return clock.instant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
  }

  private String text(Map<String, Object> row, String key, boolean required) {
    Object item = row.get(key);
    String value = item == null ? "" : item.toString().strip();
    if (value.length() > 500 || required && value.isBlank())
      throw new IllegalArgumentException(key + " is required (maximum 500 characters)");
    return value;
  }

  private Map<String, Object> actor(String id) {
    var user = repository.user(id);
    if (!"ACTIVE".equals(user.get("status")))
      throw new MarketReportingException(403, "Active account required");
    return user;
  }

  private boolean admin(String id) {
    return Set.of("SYSTEM_ADMIN", "MARKET_ADMIN").contains(actor(id).get("role"));
  }

  private void scope(String actor, String market) {
    var user = actor(actor);
    if (Set.of("SYSTEM_ADMIN", "MARKET_ADMIN").contains(user.get("role"))) return;
    if (!"MARKET_REPRESENTATIVE".equals(user.get("role")) || !repository.assigned(actor, market))
      throw new MarketReportingException(403, "Current assignment to this market is required");
  }

  private Map<String, Object> item(String kind, String id) {
    for (var row : repository.catalog(kind))
      if (id.equals(row.get("id"))
          && !Boolean.FALSE.equals(row.get("active"))
          && !Integer.valueOf(0).equals(row.get("active"))) return row;
    throw new IllegalArgumentException("Active " + kind + " record required");
  }

  private String fingerprint(Object input) {
    try {
      return java.util.Base64.getEncoder()
          .encodeToString(
              MessageDigest.getInstance("SHA-256")
                  .digest(canonical(input).getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private String canonical(Object input) {
    if (input instanceof Map<?, ?> map) {
      TreeMap<String, String> sorted = new TreeMap<>();
      for (var entry : map.entrySet())
        sorted.put(entry.getKey().toString(), canonical(entry.getValue()));
      StringBuilder result = new StringBuilder("map:");
      for (var entry : sorted.entrySet())
        result
            .append(entry.getKey().length())
            .append(":")
            .append(entry.getKey())
            .append(entry.getValue().length())
            .append(":")
            .append(entry.getValue());
      return result.toString();
    }
    if (input instanceof List<?> list) {
      List<String> values = new ArrayList<>();
      for (Object value : list) values.add(canonical(value));
      StringBuilder result = new StringBuilder("list:");
      for (String value : values) result.append(value.length()).append(":").append(value);
      return result.toString();
    }
    String value = String.valueOf(input);
    return (input == null ? "null" : input.getClass().getSimpleName())
        + ":"
        + value.length()
        + ":"
        + value;
  }

  private Map<String, Object> replay(String actor, String key, String hash) {
    if (key == null || key.length() < 8 || key.length() > 128)
      throw new IllegalArgumentException("An idempotency key is required");
    var receipt = repository.receipt(actor, key);
    if (receipt.isEmpty()) return null;
    if (!hash.equals(receipt.get("fingerprint")))
      throw new MarketReportingException(409, "This request key already has different input");
    @SuppressWarnings("unchecked")
    var value = (Map<String, Object>) receipt.get("result");
    return value;
  }

  public Map<String, Object> assign(String actor, Map<String, Object> input, String key) {
    return repository.transaction(
        () -> {
          if (!admin(actor)) throw new MarketReportingException(403, "Administrator required");
          String representative = text(input, "representativeId", true),
              market = text(input, "marketId", true);
          if (!"MARKET_REPRESENTATIVE".equals(repository.user(representative).get("role")))
            throw new IllegalArgumentException("Choose a market representative");
          item("markets", market);
          String hash = fingerprint(input);
          var replay = replay(actor, key, hash);
          if (replay != null) return replay;
          boolean active = Boolean.TRUE.equals(input.get("active"));
          repository.assign(representative, market, actor, active, now());
          repository.event(
              market, actor, active ? "MARKET_ASSIGNED" : "MARKET_UNASSIGNED", now(), input);
          Map<String, Object> result =
              Map.of("representativeId", representative, "marketId", market, "active", active);
          repository.receipt(actor, key, hash, result);
          return result;
        });
  }

  @SuppressWarnings("unchecked")
  public Map<String, Object> submit(
      String actor, Map<String, Object> input, String key, boolean publish) {
    return process(actor, input, key, publish, false);
  }

  public Map<String, Object> preview(String actor, Map<String, Object> input) {
    return process(actor, input, "", true, true);
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> process(
      String actor, Map<String, Object> input, String key, boolean publish, boolean preview) {
    return repository.transaction(
        () -> {
          String market = text(input, "marketId", true);
          scope(actor, market);
          item("markets", market);
          String date = text(input, "observedOn", true);
          LocalDate day = LocalDate.parse(date);
          if (day.isAfter(today()) || day.isBefore(today().minusYears(10)))
            throw new IllegalArgumentException(
                "Observation date is outside the supported past dates");
          Object raw = input.get("rows");
          if (!(raw instanceof List<?> list) || list.isEmpty() || list.size() > 200)
            throw new IllegalArgumentException("Submit 1 to 200 price entries");
          String hash = fingerprint(List.of(publish, input));
          var replay = preview ? null : replay(actor, key, hash);
          if (replay != null) return replay;
          List<Map<String, Object>> saved = new ArrayList<>(), errors = new ArrayList<>();
          Set<String> keys = new HashSet<>();
          Map<String, BigDecimal> wholesale = new HashMap<>();
          for (Object rawRow : list) {
            if (rawRow instanceof Map<?, ?> row
                && "WHOLESALE".equals(row.get("priceType"))
                && row.get("priceBdtPerKg") != null)
              try {
                wholesale.put(
                    Objects.toString(row.get("productId")),
                    new BigDecimal(row.get("priceBdtPerKg").toString()));
              } catch (NumberFormatException ignored) {
              }
          }
          for (int index = 0; index < list.size(); index++)
            try {
              if (!(list.get(index) instanceof Map<?, ?>))
                throw new IllegalArgumentException("Each price entry must be an object");
              Map<String, Object> row = (Map<String, Object>) list.get(index);
              String product = text(row, "productId", true), type = text(row, "priceType", true);
              item("products", product);
              if (!Set.of("WHOLESALE", "RETAIL").contains(type))
                throw new IllegalArgumentException("Unsupported price type");
              if (!keys.add(product + "|" + type))
                throw new IllegalArgumentException(
                    "Duplicate product and price type in this submission");
              String availability = text(row, "availability", false);
              if (!availability.isBlank()
                  && !Set.of("AVAILABLE", "UNAVAILABLE").contains(availability))
                throw new IllegalArgumentException("Unknown availability");
              boolean unavailable = "UNAVAILABLE".equals(availability);
              String priceText = text(row, "priceBdtPerKg", false);
              Long price = unavailable ? null : validation.microPrice(priceText);
              String reason = text(row, "reason", false), corrects = text(row, "corrects", false);
              var prior = repository.previous(product, market, type, date);
              BigDecimal previous =
                  prior.isEmpty()
                      ? null
                      : new BigDecimal(prior.get("price_micro_bdt").toString()).movePointLeft(6);
              BigDecimal wholesalePrice = wholesale.get(product);
              if ("RETAIL".equals(type) && wholesalePrice == null) {
                var recordedWholesale =
                    repository.effective(product, market, "WHOLESALE", date, "ACTUAL");
                if (!recordedWholesale.isEmpty())
                  wholesalePrice =
                      new BigDecimal(recordedWholesale.get("price_micro_bdt").toString())
                          .movePointLeft(6);
              }
              List<String> warnings =
                  unavailable
                      ? List.of()
                      : validation.warnings(
                          BigDecimal.valueOf(price, 6),
                          previous,
                          "RETAIL".equals(type) ? wholesalePrice : null);
              if (publish
                  && !preview
                  && !warnings.isEmpty()
                  && (!Boolean.TRUE.equals(row.get("confirmedAnomaly")) || reason.isBlank()))
                throw new IllegalArgumentException(
                    String.join(" ", warnings) + " Confirmation and explanation required.");
              Map<String, Object> current =
                  repository.effective(product, market, type, date, "ACTUAL");
              if (!corrects.isBlank()) {
                var original = repository.observation(corrects);
                if (!market.equals(original.get("market_id"))
                    || !product.equals(original.get("product_id"))
                    || !type.equals(original.get("price_type"))
                    || !date.equals(original.get("observed_on"))
                    || !"ACTUAL".equals(original.get("provenance"))
                    || reason.isBlank())
                  throw new IllegalArgumentException(
                      "Correction requires matching reported observation and a reason");
              }
              String id = text(row, "id", false);
              boolean create = id.isBlank();
              Map<String, Object> record = new LinkedHashMap<>();
              if (create) id = UUID.randomUUID().toString();
              else {
                var draft = repository.report(id);
                if (!actor.equals(draft.get("submitted_by"))
                    || !"DRAFT".equals(draft.get("state"))
                    || !market.equals(draft.get("market_id")))
                  throw new MarketReportingException(
                      403, "Only your assigned-market draft can be edited");
              }
              record.put("id", id);
              record.put("market_id", market);
              record.put("product_id", product);
              record.put("price_type", type);
              record.put("observed_on", date);
              record.put("price_micro", price);
              record.put("availability", unavailable ? "UNAVAILABLE" : "AVAILABLE");
              record.put("source_note", text(row, "sourceNote", false));
              record.put("submitted_by", actor);
              record.put("submitted_at", now());
              record.put(
                  "state",
                  publish
                      ? (current.isEmpty() && corrects.isBlank() ? "PUBLISHED" : "CONFLICT")
                      : "DRAFT");
              record.put("verification", "UNREVIEWED");
              record.put("demo_environment", demo ? 1 : 0);
              record.put("observation_id", null);
              Object originalId = corrects.isBlank() ? null : corrects;
              if (publish && originalId == null && !current.isEmpty())
                originalId = current.get("id");
              record.put("corrects", originalId);
              record.put("reason", reason);
              record.put("reviewed_by", null);
              record.put("reviewed_at", null);
              if (preview) {
                record.put("row", index);
                record.put("warnings", warnings);
                record.put("original", current);
                record.put(
                    "needsAcknowledgment",
                    !warnings.isEmpty()
                        && (!Boolean.TRUE.equals(row.get("confirmedAnomaly")) || reason.isBlank()));
                saved.add(record);
                continue;
              }
              repository.saveReport(record, create);
              if ("PUBLISHED".equals(record.get("state")) && !unavailable) {
                record.put("observation_id", id);
                repository.activate(record, actor, now());
                repository.saveReport(record, false);
              }
              record.put("warnings", warnings);
              repository.event(
                  id, actor, publish ? "REPORT_SUBMITTED" : "DRAFT_SAVED", now(), record);
              saved.add(record);
            } catch (IllegalArgumentException e) {
              errors.add(
                  Map.of("row", index, "message", Objects.toString(e.getMessage(), "Invalid row")));
            }
          Map<String, Object> result =
              Map.of(
                  "saved",
                  saved,
                  "errors",
                  errors,
                  "published",
                  publish,
                  "partial",
                  !errors.isEmpty() && !saved.isEmpty());
          if (!preview) repository.receipt(actor, key, hash, result);
          return result;
        });
  }

  public Map<String, Object> review(
      String actor, String id, Map<String, Object> input, String key) {
    return repository.transaction(
        () -> {
          if (!admin(actor)) throw new MarketReportingException(403, "Administrator required");
          var row = repository.report(id);
          String hash = fingerprint(List.of(id, input));
          var replay = replay(actor, key, hash);
          if (replay != null) return replay;
          if (!Set.of("DRAFT", "PUBLISHED", "CONFLICT").contains(row.get("state")))
            throw new IllegalArgumentException(
                "Only published or conflicting reported observations can be reviewed");
          String reason = text(input, "reason", true), action = text(input, "action", true);
          if (!Set.of("VERIFY", "REJECT").contains(action))
            throw new IllegalArgumentException("Choose verify or reject");
          if (action.equals("VERIFY")) {
            if (row.get("observation_id") == null) {
              var current =
                  repository.effective(
                      row.get("product_id").toString(),
                      row.get("market_id").toString(),
                      row.get("price_type").toString(),
                      row.get("observed_on").toString(),
                      "ACTUAL");
              if (!current.isEmpty()) {
                if (row.get("corrects") == null) row.put("corrects", current.get("id"));
                repository.retract(current.get("id").toString(), actor, now(), reason);
                var old = repository.reportForObservation(current.get("id").toString());
                if (!old.isEmpty()) {
                  old.put("state", "SUPERSEDED");
                  repository.saveReport(old, false);
                  repository.event(
                      old.get("id").toString(),
                      actor,
                      "SUPERSEDED",
                      now(),
                      Map.of("replacement", id, "reason", reason));
                }
              }
              if (row.get("price_micro") != null) {
                row.put("observation_id", id);
                repository.activate(row, actor, now());
              }
            }
            row.put("state", "PUBLISHED");
            row.put("verification", "VERIFIED");
          } else {
            if (row.get("observation_id") != null)
              repository.retract(row.get("observation_id").toString(), actor, now(), reason);
            row.put("state", "REJECTED");
            row.put("verification", "REJECTED");
          }
          row.put("reviewed_by", actor);
          row.put("reviewed_at", now());
          repository.saveReport(row, false);
          repository.event(
              id,
              actor,
              action,
              now(),
              Map.of(
                  "reason",
                  reason,
                  "originalPriceMicro",
                  Objects.toString(row.get("price_micro"), "UNAVAILABLE")));
          repository.receipt(actor, key, hash, row);
          return row;
        });
  }

  public List<Map<String, Object>> previousPrices(String actor, String market, String date) {
    return repository.transaction(
        () -> {
          scope(actor, market);
          LocalDate day = LocalDate.parse(date);
          if (day.isAfter(today())) throw new IllegalArgumentException("Future observation date");
          List<Map<String, Object>> result = new ArrayList<>();
          for (var product : repository.catalog("products"))
            for (String type : List.of("WHOLESALE", "RETAIL")) {
              var row =
                  repository.latest(product.get("id").toString(), market, type, date, "ACTUAL");
              if (row.isEmpty() && demo)
                row =
                    repository.latest(
                        product.get("id").toString(), market, type, date, "SIMULATED");
              if (!row.isEmpty())
                result.add(
                    Map.of(
                        "productId",
                        product.get("id"),
                        "priceType",
                        type,
                        "observedOn",
                        row.get("observed_on"),
                        "priceBdtPerKg",
                        new BigDecimal(row.get("price_micro_bdt").toString())
                            .movePointLeft(6)
                            .toPlainString(),
                        "provenance",
                        row.get("provenance"),
                        "source",
                        row.get("source")));
            }
          return result;
        });
  }

  public Map<String, Object> dashboard(String actor) {
    return repository.transaction(
        () -> {
          var user = actor(actor);
          boolean admin = admin(actor);
          if (!admin && !"MARKET_REPRESENTATIVE".equals(user.get("role")))
            throw new MarketReportingException(403, "Market reporting workspace required");
          var assignments = new ArrayList<>(repository.assignments(admin ? null : actor));
          assignments.removeIf(
              assignment ->
                  !"MARKET_REPRESENTATIVE"
                      .equals(
                          repository
                              .user(assignment.get("representative_id").toString())
                              .get("role")));
          var reports = repository.reports(admin ? null : actor);
          var counts = repository.dailyCounts(admin ? null : actor, today().toString());
          Set<String> activeMarkets = new HashSet<>();
          for (var assignment : assignments)
            if ("1".equals(assignment.get("active").toString()))
              activeMarkets.add(assignment.get("market_id").toString());
          long active = activeMarkets.size();
          long activeProducts = 0;
          for (var product : repository.catalog("products"))
            if (!Boolean.FALSE.equals(product.get("active"))) activeProducts++;
          Map<String, Object> result = new LinkedHashMap<>();
          result.put(
              "coverage",
              repository.coverage(today().toString()).stream()
                  .filter(row -> admin || activeMarkets.contains(row.get("market_id")))
                  .toList());
          result.put("productCount", activeProducts);
          result.put("actorId", actor);
          if (admin) {
            result.putAll(repository.marketMetrics(today().toString()));
            int total = 0;
            for (var location : repository.catalog("markets"))
              if (!Boolean.FALSE.equals(location.get("active"))) total++;
            result.put("totalMarkets", total);
            result.put(
                "awaitingMarkets",
                Math.max(0, total - ((Number) result.get("updatedMarkets")).intValue()));
          }
          result.putAll(
              Map.of(
                  "assignments",
                  assignments,
                  "reports",
                  reports,
                  "updatedProducts",
                  counts.get("products"),
                  "remainingEntries",
                  Math.max(
                      0,
                      active * activeProducts * 2 - ((Number) counts.get("entries")).longValue()),
                  "today",
                  today().toString(),
                  "demoEnvironment",
                  demo,
                  "warningThreshold",
                  validation.getThreshold().toPlainString()));
          return result;
        });
  }

  public Map<String, Object> discardDraft(String actor, String id) {
    return repository.transaction(
        () -> {
          var report = repository.report(id);
          scope(actor, report.get("market_id").toString());
          if (!actor.equals(report.get("submitted_by")) || !"DRAFT".equals(report.get("state")))
            throw new MarketReportingException(403, "Only your own draft can be discarded");
          report.put("state", "REJECTED");
          report.put("reason", "Discarded by reporter");
          repository.saveReport(report, false);
          repository.event(id, actor, "DRAFT_DISCARDED", now(), Map.of());
          return Map.of("id", id);
        });
  }

  public List<Map<String, Object>> reportPage(String actor, int page) {
    if (page < 0 || page > 100000) throw new IllegalArgumentException("Invalid report page");
    return repository.transaction(
        () -> {
          boolean manager = admin(actor);
          if (!manager && !"MARKET_REPRESENTATIVE".equals(actor(actor).get("role")))
            throw new MarketReportingException(403, "Market reporting workspace required");
          Map<String, Object> names = new HashMap<>();
          List<Map<String, Object>> result = new ArrayList<>();
          for (var report : repository.reportPage(manager ? null : actor, page)) {
            var view = new LinkedHashMap<>(report);
            String reporter = report.get("submitted_by").toString();
            view.put(
                "reporter",
                names.computeIfAbsent(reporter, id -> displayName(repository.user(id))));
            Object original = report.get("corrects");
            if (original != null)
              view.put(
                  "originalPriceMicro",
                  repository.observation(original.toString()).get("price_micro_bdt"));
            result.add(view);
          }
          return result;
        });
  }

  private Object displayName(Map<String, Object> person) {
    return person.getOrDefault("display_name", person.get("displayName"));
  }

  public Map<String, Object> reportDetail(String actor, String id) {
    return repository.transaction(
        () -> {
          var row = new LinkedHashMap<>(repository.report(id));
          if (!admin(actor) && !actor.equals(row.get("submitted_by")))
            throw new MarketReportingException(403, "Reporting history permission required");
          row.put("reporter", displayName(repository.user(row.get("submitted_by").toString())));
          Object reviewer = row.get("reviewed_by");
          if (reviewer != null)
            row.put("reviewer", displayName(repository.user(reviewer.toString())));
          Object original = row.get("corrects");
          if (original != null) row.put("original", repository.observation(original.toString()));
          row.put("events", repository.events(id));
          return row;
        });
  }

  public List<Map<String, Object>> history(String actor, String id) {
    return repository.transaction(
        () -> {
          var row = repository.report(id);
          if (!admin(actor) && !actor.equals(row.get("submitted_by")))
            throw new MarketReportingException(403, "Reporting history permission required");
          return repository.events(id);
        });
  }
}
