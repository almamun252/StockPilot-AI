package bd.edu.diu.stockpilot.application.market;

import bd.edu.diu.stockpilot.analysis.market.*;
import bd.edu.diu.stockpilot.api.dto.MarketRequests.*;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InsufficientMarketDataException;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.util.*;
import java.math.*;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.transaction.support.TransactionTemplate;

public final class MarketApplicationService {
  private final MarketRepository repository;
  private final CatalogRepository catalog;
  private final AccountService accounts;
  private final RecordedOperations operations;
  private final TransactionTemplate transactions;
  private final Clock clock;

  public MarketApplicationService(
      MarketRepository repository,
      CatalogRepository catalog,
      AccountService accounts,
      RecordedOperations operations,
      TransactionTemplate transactions,
      Clock clock) {
    this.repository = repository;
    this.catalog = catalog;
    this.accounts = accounts;
    this.operations = operations;
    this.transactions = transactions;
    this.clock = clock;
  }

  private void read(String actor) {
    accounts.requireActive(actor);
  }

  private void writer(String actor) {
    if (!Set.of(Role.SYSTEM_ADMIN,Role.MARKET_ADMIN).contains(accounts.requireActive(actor).getUser().getRole())) {
      throw new AccountException(
          AccountException.Kind.FORBIDDEN, "Administrator required for trusted market data");
    }
  }

  private String id() {
    return UUID.randomUUID().toString();
  }

  private LocalDate today() {
    return clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate();
  }

  private String normalized(String value) {
    return CsvPriceReader.normalizeMarketName(value);
  }

  public String priceType(String type) {
    if (!Set.of("WHOLESALE", "RETAIL").contains(type)) {
      throw new IllegalArgumentException("priceType must be WHOLESALE or RETAIL");
    }
    return type;
  }

  private void range(LocalDate from, LocalDate to) {
    Objects.requireNonNull(from);
    Objects.requireNonNull(to);
    if (from.isBefore(LocalDate.of(1900, 1, 1)) || from.isAfter(to) || to.isAfter(today())) {
      throw new IllegalArgumentException("Historical date range must be1900..today in Asia/Dhaka");
    }
  }

  private void identity(String product, String market, String type, DataProvenance provenance) {
    catalog.product(Checks.id(product));
    repository.market(Checks.id(market));
    priceType(type);
    Objects.requireNonNull(provenance);
  }

  public List<Map<String, Object>> locations(String actor, String district, int page, int size) {
    BillingApplicationService.page(page, size);
    return transactions.execute(
        s -> {
          read(actor);
          return repository.markets(district == null ? null : normalized(district), page, size);
        });
  }

  public Map<String, Object> location(String actor, String id) {
    return transactions.execute(
        s -> {
          read(actor);
          return repository.market(Checks.id(id));
        });
  }

  public Map<String, Object> createLocation(String actor, Location body, String key) {
    String result =
        operations.execute(
            actor,
            "P09_LOCATION",
            key,
            () -> {var role=accounts.requireActive(actor).getUser().getRole();if(role!=Role.SYSTEM_ADMIN&&role!=Role.MARKET_ADMIN)throw new AccountException(AccountException.Kind.FORBIDDEN,"Market administrator required");},
            () -> {
              String id = id();
              repository.saveMarket(
                  id,
                  normalized(body.getName()),
                  normalized(body.getLocation()),
                  normalized(body.getDistrict()),
                  actor,
                  clock.instant());
              return id;
            },
            body.getName(),
            body.getLocation(),
            body.getDistrict());
    return transactions.execute(
        s -> {
          read(actor);
          return repository.market(result);
        });
  }

  private MarketPriceRecord validate(Observation body) {
    identity(body.getProductId(), body.getMarketId(), body.getPriceType(), body.getProvenance());
    range(body.getObservedOn(), body.getObservedOn());
    Checks.text(body.getSource(), "Data source");
    Checks.text(body.getSourceReference(), "Source reference");
    if (body.getVerified() == null
        || body.getProvenance() == DataProvenance.ACTUAL && !body.getVerified()) {
      throw new IllegalArgumentException(
          "ACTUAL observations require explicit manual verification attestation");
    }
    BigDecimal price = Objects.requireNonNull(body.getPriceBdt());
    if (price.signum() <= 0
        || price.scale() > 6
        || price.scale() < -12
        || price.precision() > 20
        || price.compareTo(new BigDecimal("1000000000")) > 0) {
      throw new IllegalArgumentException("Positive price with at most six decimals required");
    }
    String unit = Checks.text(body.getUnit(), "Unit").toUpperCase(Locale.ROOT);
    price =
        switch (unit) {
          case "KG" -> price;
          case "GRAM" -> price.multiply(BigDecimal.valueOf(1000));
          case "TONNE" -> price.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
          default -> throw new IllegalArgumentException("Supported units are KG, GRAM and TONNE");
        };
    return new MarketPriceRecord(
        body.getProductId(), body.getMarketId(), body.getObservedOn(), price, body.getProvenance());
  }

  private String insert(String actor, Observation body) {
    var row = validate(body);
    if (repository.duplicate(
        row.getProductId(),
        row.getMarket(),
        body.getPriceType(),
        row.getProvenance(),
        row.getBusinessDate())) {
      throw new IllegalArgumentException(
          "Duplicate active observation for product/market/type/provenance/date");
    }
    String id = id();
    repository.saveObservation(
        id,
        row,
        body.getPriceType(),
        Checks.text(body.getSource(), "Source"),
        Checks.text(body.getSourceReference(), "Reference"),
        body.getVerified(),
        actor,
        clock.instant());
    return id;
  }

  public Map<String, Object> create(String actor, Observation body, String key) {
    String result =
        operations.execute(
            actor,
            "P09_OBSERVATION",
            key,
            () -> writer(actor),
            () -> insert(actor, body),
            body.getProductId(),
            body.getMarketId(),
            body.getPriceType(),
            body.getProvenance(),
            body.getObservedOn(),
            body.getPriceBdt(),
            body.getUnit(),
            body.getSource(),
            body.getSourceReference(),
            body.getVerified());
    return observation(actor, result);
  }

  public Map<String, Object> observation(String actor, String id) {
    return transactions.execute(
        s -> {
          read(actor);
          return observationView(repository.observation(Checks.id(id)));
        });
  }

  public Map<String, Object> retract(String actor, String id, String reason, String key) {
    operations.execute(
        actor,
        "P09_RETRACT",
        key,
        () -> writer(actor),
        () -> {
          repository.observation(Checks.id(id));
          repository.retract(id, Checks.text(reason, "Reason"), actor, clock.instant());
          return id;
        },
        id,
        reason);
    return observation(actor, id);
  }

  private Map<String, Object> observationView(Map<String, Object> row) {
    Map<String, Object> out = new LinkedHashMap<>();
    for (String field :
        List.of(
            "id",
            "product_id",
            "market_id",
            "price_type",
            "provenance",
            "observed_on",
            "unit",
            "source",
            "source_reference",
            "created_at",
            "status",
            "retraction_reason",
            "retracted_at",
            "origin",
            "verification",
            "demo_environment")) {
      out.put(field, row.get(field));
    }
    out.put(
        "priceBdtPerKg",
        BigDecimal.valueOf(((Number) row.get("price_micro_bdt")).longValue(), 6).toPlainString());
    out.put("currency", "BDT");
    out.put("historical", LocalDate.parse(row.get("observed_on").toString()).isBefore(today()));
    out.put("manuallyAttested", ((Number) row.get("verified")).intValue() == 1);
    return out;
  }

  public List<Map<String, Object>> observations(
      String actor,
      String product,
      String market,
      String type,
      DataProvenance provenance,
      LocalDate from,
      LocalDate to,
      boolean retracted,
      int page,
      int size) {
    BillingApplicationService.page(page, size);
    return transactions.execute(
        s -> {
          read(actor);
          identity(product, market, type, provenance);
          range(from, to);
          List<Map<String, Object>> out = new ArrayList<>();
          for (var row :
              repository.observations(
                  product, market, type, provenance, from, to, retracted, page, size)) {
            out.add(observationView(row));
          }
          return out;
        });
  }

  public List<Map<String, Object>> seriesRows(
      String product,
      String market,
      String type,
      DataProvenance provenance,
      LocalDate from,
      LocalDate to) {
    identity(product, market, type, provenance);
    range(from, to);
    var rows = repository.series(product, market, type, provenance, from, to);
    if (rows.size() > 3660) {
      throw new IllegalArgumentException("Reduce range to at most3660 observations");
    }
    return rows;
  }

  public static List<MarketPriceRecord> domainRows(List<Map<String, Object>> rows) {
    List<MarketPriceRecord> result = new ArrayList<>();
    for (var row : rows) {
      result.add(
          new MarketPriceRecord(
              row.get("product_id").toString(),
              row.get("market_id").toString(),
              LocalDate.parse(row.get("observed_on").toString()),
              BigDecimal.valueOf(((Number) row.get("price_micro_bdt")).longValue(), 6),
              DataProvenance.valueOf(row.get("provenance").toString())));
    }
    return result;
  }

  public Map<String, Object> analysis(
      String actor,
      String product,
      String market,
      String type,
      DataProvenance provenance,
      LocalDate from,
      LocalDate to) {
    return transactions.execute(
        s -> {
          read(actor);
          var rows = seriesRows(product, market, type, provenance, from, to);
          List<Map<String, Object>> series = new ArrayList<>();
          for (var row : rows) {
            series.add(observationView(row));
          }
          return Map.of(
              "productId",
              product,
              "marketId",
              market,
              "priceType",
              type,
              "provenance",
              provenance,
              "currency",
              "BDT",
              "unit",
              "KG",
              "series",
              series,
              "analysis",
              new MarketAnalysis().trends(domainRows(rows)));
        });
  }

  private String sha(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA256 unavailable", ex);
    }
  }

  public Map<String, Object> importCsv(String actor, byte[] content, String key) {
    String hash = sha(content);
    String result =
        operations.execute(
            actor,
            "P09_IMPORT",
            key,
            () -> writer(actor),
            () -> {
              var parser = new MarketCsvImporter();
              var lines = parser.lines(content);
              List<Map<String, Object>> errors = new ArrayList<>();
              int accepted = 0;
              for (int i = 0; i < lines.size(); i++) {
                try {
                  insert(actor, parser.row(lines.get(i)));
                  accepted++;
                } catch (AccountException ex) {
                  if (ex.getKind() != AccountException.Kind.NOT_FOUND) {
                    throw ex;
                  }
                  errors.add(
                      Map.of("row", i + 2, "reason", "Unknown mapped productId or marketId"));
                } catch (IllegalArgumentException
                    | ArithmeticException
                    | java.time.DateTimeException ex) {
                  String reason =
                      ex instanceof java.time.DateTimeException
                          ? "Invalid ISO observation date"
                          : ex instanceof NumberFormatException
                              ? "Invalid decimal price or field value"
                              : "Invalid row: " + ex.getMessage();
                  errors.add(
                      Map.of(
                          "row",
                          i + 2,
                          "reason",
                          reason.substring(0, Math.min(254, reason.length()))));
                }
              }
              String id = id();
              repository.saveImport(id, actor, clock.instant(), hash, accepted, errors);
              return id;
            },
            hash);
    return importResult(actor, result);
  }

  public Map<String, Object> importResult(String actor, String id) {
    return transactions.execute(
        s -> {
          writer(actor);
          return repository.importResult(Checks.id(id));
        });
  }

  public PriceForecastingStrategy strategy(Forecast body) {
    var window = new ForecastWindow(body.getWindowDays(), body.getMaximumRatio());
    // Interface abstraction and overriding select real algorithms through runtime polymorphism.
    return switch (body.getAlgorithm()) {
      case "SIMPLE_MOVING_AVERAGE" -> new SimpleMovingAverage(window);
      case "WEIGHTED_MOVING_AVERAGE" -> new WeightedMovingAverage(window);
      case "LINEAR_REGRESSION" -> new LinearRegression(window);
      default -> throw new IllegalArgumentException("Unknown forecasting algorithm");
    };
  }

  private void configuration(Forecast body) {
    if (!Set.of(7, 14, 30).contains(body.getHorizonDays())) {
      throw new IllegalArgumentException("Horizon must be7,14 or30 days");
    }
    strategy(body);
    identity(body.getProductId(), body.getMarketId(), body.getPriceType(), body.getProvenance());
    range(body.getCutoff(), body.getCutoff());
  }

  public Map<String, Object> generate(String actor, Forecast body, String key) {
    try {
      String result =
          operations.execute(
              actor,
              "P09_FORECAST",
              key,
              () -> read(actor),
              () -> {
                configuration(body);
                var rows =
                    seriesRows(
                        body.getProductId(),
                        body.getMarketId(),
                        body.getPriceType(),
                        body.getProvenance(),
                        body.getCutoff().minusDays(body.getWindowDays() - 1L),
                        body.getCutoff());
                if (rows.isEmpty()
                    || !rows.get(rows.size() - 1)
                        .get("observed_on")
                        .equals(body.getCutoff().toString())) {
                  throw new InsufficientMarketDataException("No observation on requested cutoff");
                }
                var forecast =
                    strategy(body)
                        .forecast(
                            domainRows(rows), body.getCutoff().plusDays(body.getHorizonDays()));
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("product", body.getProductId());
                data.put("market", body.getMarketId());
                data.put("type", body.getPriceType());
                data.put("provenance", body.getProvenance().name());
                data.put("generated", clock.instant().toString());
                data.put("cutoff", forecast.getAsOfDate().toString());
                data.put("target", forecast.getTargetDate().toString());
                data.put("micro", forecast.getPredictedPrice().movePointRight(6).longValueExact());
                data.put("algorithm", forecast.getMethod());
                data.put("window", body.getWindowDays());
                data.put("horizon", body.getHorizonDays());
                data.put("ratio", body.getMaximumRatio().toPlainString());
                data.put("actor", actor);
                List<String> inputs = new ArrayList<>();
                for (var row : rows) {
                  inputs.add(row.get("id").toString());
                }
                String id = id();
                repository.saveForecast(id, data, inputs);
                return id;
              },
              body.getProductId(),
              body.getMarketId(),
              body.getPriceType(),
              body.getProvenance(),
              body.getCutoff(),
              body.getHorizonDays(),
              body.getWindowDays(),
              body.getAlgorithm(),
              body.getMaximumRatio());
      return forecast(actor, result);
    } catch (InsufficientMarketDataException ex) {
      return Map.of(
          "status", "INSUFFICIENT_DATA", "reason", ex.getMessage(), "forecastCreated", false);
    }
  }

  public Map<String, Object> forecastView(Map<String, Object> row) {
    Map<String, Object> out = new LinkedHashMap<>(row);
    out.remove("created_by");
    out.remove("price_micro_bdt");
    out.put(
        "predictedPriceBdtPerKg",
        BigDecimal.valueOf(((Number) row.get("price_micro_bdt")).longValue(), 6).toPlainString());
    out.put("kind", "CALCULATED_FORECAST");
    out.put("verificationStatus", "UNVERIFIED_PENDING_PHASE12");
    out.put("currency", "BDT");
    out.put("unit", "KG");
    boolean retracted = false;
    List<Map<String, Object>> sources = new ArrayList<>();
    List<String> ids = new ArrayList<>();
    for (var input : repository.forecastInputs(row.get("id").toString())) {
      ids.add(input.get("id").toString());
      Map<String, Object> evidence = new LinkedHashMap<>();
      for (String field :
          List.of(
              "id",
              "provenance",
              "origin",
              "verification",
              "demo_environment",
              "observed_on",
              "source")) evidence.put(field, input.get(field));
      sources.add(evidence);
      if (!"ACTIVE".equals(input.get("status"))) {
        retracted = true;
      }
    }
    out.put("inputSources", sources);
    out.put(
        "sourcePolicy",
        "Explicit provenance; generated and reported series never mixed. Reviewed demo reports"
            + " remain demo data.");
    out.put("inputObservationIds", ids);
    out.put("hasRetractedInputs", retracted);
    return out;
  }

  public Map<String, Object> forecast(String actor, String id) {
    return transactions.execute(
        s -> {
          read(actor);
          return forecastView(repository.forecast(Checks.id(id)));
        });
  }

  public List<Map<String, Object>> forecasts(
      String actor,
      String product,
      String market,
      String type,
      DataProvenance provenance,
      int page,
      int size) {
    BillingApplicationService.page(page, size);
    return transactions.execute(
        s -> {
          read(actor);
          identity(product, market, type, provenance);
          List<Map<String, Object>> out = new ArrayList<>();
          for (var row : repository.forecasts(product, market, type, provenance, page, size)) {
            out.add(forecastView(row));
          }
          return out;
        });
  }

  public Map<String, Object> evaluate(String actor, Forecast body, LocalDate from) {
    return transactions.execute(
        s -> {
          writer(actor);
          configuration(body);
          if (body.getProvenance() != DataProvenance.ACTUAL) {
            throw new IllegalArgumentException("Accuracy evaluation requires actual observations");
          }
          var rows =
              seriesRows(
                  body.getProductId(),
                  body.getMarketId(),
                  body.getPriceType(),
                  DataProvenance.ACTUAL,
                  from,
                  body.getCutoff());
          if (rows.size() > 730) {
            throw new IllegalArgumentException(
                "Evaluation range limited to730 observations per request");
          }
          var out =
              new LinkedHashMap<>(
                  new MarketAnalysis()
                      .evaluate(domainRows(rows), strategy(body), body.getHorizonDays()));
          out.put("verificationStatus", "UNVERIFIED_PENDING_PHASE12");
          out.put("evaluationOf", "ALGORITHM_WALK_FORWARD_NOT_PERSISTED_FORECAST_ACCURACY");
          return out;
        });
  }
}
