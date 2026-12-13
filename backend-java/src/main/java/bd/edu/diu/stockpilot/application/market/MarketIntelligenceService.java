package bd.edu.diu.stockpilot.application.market;

import bd.edu.diu.stockpilot.api.dto.CatalogRequests;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.Location;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.repository.MarketReportingRepository;
import bd.edu.diu.stockpilot.service.market.MarketReportingException;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

public final class MarketIntelligenceService {
  private final MarketReportingRepository repository;
  private final AccountService accounts;
  private final CatalogService catalog;
  private final MarketApplicationService markets;
  private final JsonMapper json;

  public MarketIntelligenceService(
      MarketReportingRepository repository,
      AccountService accounts,
      CatalogService catalog,
      MarketApplicationService markets,
      JsonMapper json) {
    this.repository = repository;
    this.accounts = accounts;
    this.catalog = catalog;
    this.markets = markets;
    this.json = json;
  }

  public Map<String, Object> list(String actor, String kind, String q, int page, int size) {
    accounts.requireActive(actor);
    if (page < 0 || size < 1 || size > 100 || q.length() > 120)
      throw new IllegalArgumentException("Invalid catalog search");
    List<Map<String, Object>> result = new ArrayList<>();
    String search =
        java.text.Normalizer.normalize(q, java.text.Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    for (var row : repository.catalog(kind)) {
      String names =
          java.text.Normalizer.normalize(
                  row.get("id")
                      + " "
                      + row.get("nameEn")
                      + " "
                      + row.get("nameBn")
                      + " "
                      + row.get("regionEn")
                      + " "
                      + row.get("regionBn"),
                  java.text.Normalizer.Form.NFC)
              .toLowerCase(Locale.ROOT);
      if (names.contains(search)) result.add(row);
    }
    int start = (int) Math.min(result.size(), (long) page * size);
    return Map.of(
        "items",
        result.subList(start, Math.min(result.size(), start + size)),
        "total",
        result.size(),
        "page",
        page,
        "size",
        size);
  }

  public Map<String, Object> get(String actor, String kind, String id) {
    accounts.requireActive(actor);
    for (var row : repository.catalog(kind)) if (id.equals(row.get("id"))) return row;
    throw new MarketReportingException(404, "Catalog record unavailable");
  }

  public Map<String, Object> save(
      String actor, String kind, String target, Map<String, Object> input, String key) {
    return repository.transaction(
        () -> {
          String id = target;
          var role=accounts.requireActive(actor).getUser().getRole();
          if(role!=bd.edu.diu.stockpilot.domain.enums.Role.SYSTEM_ADMIN&&!(role==bd.edu.diu.stockpilot.domain.enums.Role.MARKET_ADMIN&&kind.equals("markets")))throw new MarketReportingException(403,"Market or system administrator required");
          if (key == null || key.length() < 8 || key.length() > 128)
            throw new IllegalArgumentException("Mutation key required");
          String fingerprint =
              kind + "|" + id + "|" + json.writeValueAsString(new TreeMap<>(input));
          var receipt = repository.receipt(actor, key);
          if (!receipt.isEmpty()) {
            if (!fingerprint.equals(receipt.get("fingerprint")))
              throw new MarketReportingException(409, "Mutation key has different catalog input");
            @SuppressWarnings("unchecked")
            var result = (Map<String, Object>) receipt.get("result");
            return result;
          }
          Map<String, Object> names = new LinkedHashMap<>(input);
          String english =
              Objects.toString(input.get("nameEn"), Objects.toString(input.get("name"), ""))
                  .strip();
          String bangla = Objects.toString(input.get("nameBn"), "").strip();
          if (english.isEmpty() || english.length() > 254 || bangla.length() > 254)
            throw new IllegalArgumentException(
                "English name required; names must be at most 254 characters");
          Map<String, Object> core = new LinkedHashMap<>(input);
          for (String extra : List.of("nameEn", "nameBn", "regionEn", "regionBn", "metadataOnly"))
            core.remove(extra);
          core.put("name", english);
          if (Boolean.TRUE.equals(input.get("metadataOnly")) && id != null) {
            boolean found = false;
            for (var row : repository.catalog(kind)) if (id.equals(row.get("id"))) found = true;
            if (!found) throw new IllegalArgumentException("Catalog record missing");
            if (!kind.equals("markets") && input.get("active") instanceof Boolean active)
              catalog.status(
                  actor,
                  kind.equals("products") ? "product" : "category",
                  id,
                  active,
                  java.util
                      .UUID
                      .nameUUIDFromBytes(
                          ("status:" + key).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                      .toString());
          } else if (kind.equals("markets")) {
            if (id == null) {
              Location body = new Location();
              body.setName(english);
              body.setDistrict(
                  Objects.toString(
                      input.get("district"), Objects.toString(input.get("regionEn"), "")));
              body.setLocation(Objects.toString(input.get("location"), ""));
              id = markets.createLocation(actor, body, key).get("id").toString();
            } else {
              boolean found = false;
              for (var row : repository.catalog(kind)) if (id.equals(row.get("id"))) found = true;
              if (!found) throw new IllegalArgumentException("Market not found");
            }
          } else if (kind.equals("product-categories")) {
            var body = json.convertValue(core, CatalogRequests.Category.class);
            id =
                catalog
                    .saveCategory(
                        actor, id, body.getName(), body.getDescription(), body.getActive(), key)
                    .getDomain()
                    .getId();
          } else if (kind.equals("products")) {
            if (id != null) core.put("name", catalog.product(actor, id).getDomain().getName());
            var body = json.convertValue(core, CatalogRequests.ProductItem.class);
            id =
                catalog
                    .saveProduct(
                        actor,
                        id,
                        body.getName(),
                        body.getCategoryId(),
                        body.getDescription(),
                        body.getMeasurementUnit(),
                        body.getShelfLifeDays(),
                        body.getMinimumCelsius(),
                        body.getMaximumCelsius(),
                        body.getRequiresAirflow(),
                        body.getAllowedStorageTypes(),
                        body.getActive(),
                        key)
                    .getDomain()
                    .getId();
          } else throw new IllegalArgumentException("Unknown catalog kind");
          names.put("nameEn", english);
          names.put("nameBn", bangla.isBlank() ? null : bangla);
          if (!names.containsKey("regionEn")) names.put("regionEn", input.get("district"));
          repository.localize(kind, id, names);
          repository.event(
              id,
              actor,
              "CATALOG_LOCALIZED",
              java.time.Instant.now().toString(),
              Map.of("kind", kind));
          for (var row : repository.catalog(kind))
            if (id.equals(row.get("id"))) {
              repository.receipt(actor, key, fingerprint, row);
              return row;
            }
          throw new IllegalStateException("Saved catalog record missing");
        });
  }
}
