# Verified Java OOP concept mapping - Phase 03

**Phase06:** [actual inventory OOP evidence](INVENTORY_OOP_EVIDENCE.md) supplements the unchanged38 records and25 official lecture topics.217 tests and all three packaged smokes pass; no annotation-only OOP claim.

**Phase05:** [actual catalog/facility OOP evidence](CATALOG_AND_FACILITY_OOP.md) supplements the unchanged38 records below. All25 original lecture mappings remain valid.174 tests and both packaged smokes pass.

**Phase04 supplement:** [actual integration evidence](SPRING_SECURITY_INTEGRATION.md). Original38 records below are preserved; database/HTTP runtime evidence remains pending.

Daffodil International University, **CSE221 Object Oriented Programming, Fall2026**. All 25 explicitly supplied lecture topics now have actual source evidence and relevant executed tests. This does **not** claim complete course-objective/final academic validation: the event-driven Java GUI objective is deferred, and the grading rubric/instructor sign-off is outstanding.

Java compilation/build/tests/demos were verified on installed Java 25 with release21; Java 21 runtime execution is **not verified**. See [Phase 03 report](../PHASE03_COMPLETION_REPORT.md). Every path below exists; excerpts are copied from current source, not pseudocode.

## Coverage matrix

| Concept | Syllabus category | Implementation/evidence | CLO |
| --- | --- | --- | --- |
| Java programming fundamentals | Official | Verified core source/test; evidence 1 below | CLO2, CLO4 |
| Classes and objects | Official | Verified core source/test; evidence 2 below | CLO1, CLO2 |
| Class members and methods | Official | Verified core source/test; evidence 3 below | CLO1, CLO2 |
| Constructors | Official | Verified core source/test; evidence 4 below | CLO2, CLO4 |
| Encapsulation | Official | Verified core source/test; evidence 5 below | CLO2, CLO4 |
| Inheritance | Official | Verified core source/test; evidence 6 below | CLO1, CLO3 |
| Abstraction | Official | Verified core source/test; evidence 7 below | CLO2, CLO3 |
| Polymorphism | Official | Verified core source/test; evidence 8 below | CLO3, CLO4 |
| Method overloading | Official | Verified core source/test; evidence 9 below | CLO2, CLO4 |
| Method overriding | Official | Verified core source/test; evidence 10 below | CLO3, CLO4 |
| Interfaces | Official | Verified core source/test; evidence 11 below | CLO2, CLO3 |
| Scanner class | Official | Verified core source/test; evidence 12 below | CLO2, CLO4 |
| Math class | Official | Verified core source/test; evidence 13 below | CLO2, CLO4 |
| String class | Official | Verified core source/test; evidence 14 below | CLO2, CLO4 |
| Arrays | Official | Verified core source/test; evidence 15 below | CLO1, CLO3 |
| Basic Java I/O | Official | Verified core source/test; evidence 16 below | CLO2, CLO4 |
| Type casting | Official | Verified core source/test; evidence 17 below | CLO2, CLO3 |
| Super keyword | Official | Verified core source/test; evidence 18 below | CLO3 |
| Association | Official | Verified core source/test; evidence 19 below | CLO1, CLO4 |
| Aggregation | Official | Verified core source/test; evidence 20 below | CLO1, CLO4 |
| Composition | Official | Verified core source/test; evidence 21 below | CLO1, CLO4 |
| Dependency | Official | Verified core source/test; evidence 22 below | CLO1, CLO4 |
| Exception handling | Official | Verified core source/test; evidence 23 below | CLO2, CLO4 |
| UML class modeling | Official | Verified core source/test; evidence 24 below | CLO1 |
| UML to Java code conversion | Official | Verified core source/test; evidence 25 below | CLO1, CLO2, CLO3 |
| Constructor overloading | Related | Verified core source/test; evidence 26 below | CLO2, CLO4 |
| Abstract classes and abstract methods | Related | Verified core source/test; evidence 27 below | CLO3 |
| Compile-time polymorphism | Related | Verified core source/test; evidence 28 below | CLO2, CLO4 |
| Runtime polymorphism | Related | Verified core source/test; evidence 29 below | CLO3, CLO4 |
| Access modifiers | Related | Verified core source/test; evidence 30 below | CLO2, CLO4 |
| This keyword | Related | Verified core source/test; evidence 31 below | CLO2, CLO4 |
| Try, catch, finally, throw, and throws | Related | Verified core source/test; evidence 32 below | CLO2, CLO4 |
| Custom exceptions using inheritance | Related | Verified core source/test; evidence 33 below | CLO3, CLO4 |
| Collections | Supplementary | Verified core source/test; evidence 34 below | CLO2, CLO4 |
| Generics | Supplementary | Verified core source/test; evidence 35 below | CLO2, CLO4 |
| Enums | Supplementary | Verified core source/test; evidence 36 below | CLO2, CLO4 |
| Static | Supplementary | Verified core source/test; evidence 37 below | CLO2, CLO4 |
| Final | Supplementary | Verified core source/test; evidence 38 below | CLO2, CLO4 |
| Event-driven Java GUI objective | Official course objective | Deferred; optional Swing necessity unconfirmed, prohibited in Phase 03 | CLO2, CLO4 |
| Multithreading | Supplementary | Deferred to justified scheduling/concurrency work in Phases09/12; synchronized guards alone are not a full thread demonstration | CLO2, CLO4 |

## Actual source evidence

### 1. Java programming fundamentals

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java)

**Class:** `StorageConsoleDemo`. **Method/member:** `readQuantity`. Source excerpt starts at line 12:

```java
        while (scanner.hasNextLine()) {
            String input = scanner.nextLine().strip();
            try {
                return Checks.quantity(new BigDecimal(input));
```

- **How:** A loop parses text, handles invalid input and returns a validated quantity.
- **Why:** Accept input explicitly instead of relying on framework coercion.
- **Real business purpose:** Prevent malformed stock requests.
- **Simple viva explanation:** A loop parses text, handles invalid input and returns a validated quantity.
- **Relevant automated test:** [PortsAndFileTest.scannerRejectsBadValuesAndReadsRealValidatedQuantity](../../backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java) (passed).
- **Expected viva question:** Why keep reading after bad input?
- **Answer:** The input has not changed inventory; the user can correct it.

### 2. Classes and objects

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO2.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java)

**Class:** `StorageBatch`. **Method/member:** `StorageBatch`. Source excerpt starts at line 32:

```java
    StorageBatch(String id, StockDeposit deposit, StorageUnit unit, StorageRate rate, LocalDate expiresOn) {
        this.id = Checks.id(id);
        this.deposit = Objects.requireNonNull(deposit);
        this.unit = Objects.requireNonNull(unit);
```

- **How:** A batch object holds one allocated deposit, remaining quantity and history.
- **Why:** Represent a real stored lot as state plus behavior.
- **Real business purpose:** Trace separately owned goods.
- **Simple viva explanation:** A batch object holds one allocated deposit, remaining quantity and history.
- **Relevant automated test:** [StorageAndInventoryTest.validDepositPreservesOwnerAndUsesCapacity](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** What does a batch represent?
- **Answer:** One accepted owner/product deposit stored in one unit.

### 3. Class members and methods

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO2.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/Product.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/product/Product.java)

**Class:** `Product`. **Method/member:** `allows`. Source excerpt starts at line 11:

```java
    private final String name;
    private final ProductCategory category;
    private final StorageConditions requirements;
    private final Set<StorageType> allowedStorageTypes;
```

- **How:** Private product members describe requirements; allows exposes a controlled query.
- **Why:** Keep product facts and valid queries together.
- **Real business purpose:** Reject unsupported storage modes.
- **Simple viva explanation:** Private product members describe requirements; allows exposes a controlled query.
- **Relevant automated test:** [UserAndProductTest.productStorageAllowlistIsDefensivelyCopied](../../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java) (passed).
- **Expected viva question:** Is a Product the customer's inventory?
- **Answer:** No; it is the shared definition. Each batch tracks ownership and quantity.

### 4. Constructors

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java)

**Class:** `StorageRate`. **Method/member:** `StorageRate`. Source excerpt starts at line 27:

```java
        this.id = Checks.id(id);
        this.unitId = Checks.id(unitId);
        this.effectiveFrom = Checks.instant(from);
        this.period = Objects.requireNonNull(period);
```

- **How:** Explicit construction validates identity, effective time, decimal terms and currency.
- **Why:** Prevent invalid terms from entering a batch.
- **Real business purpose:** Keep lifetime billing terms trustworthy.
- **Simple viva explanation:** Explicit construction validates identity, effective time, decimal terms and currency.
- **Relevant automated test:** [BillingAndInvoiceTest.invalidRatesCurrencyAndPrecisionAreRejected](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Why validate in the constructor?
- **Answer:** Every usable rate starts valid, before calculations or allocation.

### 5. Encapsulation

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java)

**Class:** `StorageBatch`. **Method/member:** `executeRelease`. Source excerpt starts at line 96:

```java
        if (quantity.compareTo(remainingKg) > 0) {
            throw new InsufficientStockException("Requested withdrawal exceeds remaining stock");
        }
        StorageCharge pending = at.equals(billedUntil) ? null : calculateSegment(at, billing);
```

- **How:** Private remainingKg changes only after validated release preparation.
- **Why:** Unrestricted setters would bypass quantity and billing rules.
- **Real business purpose:** Prevent negative stock and half-completed operations.
- **Simple viva explanation:** Private remainingKg changes only after validated release preparation.
- **Relevant automated test:** [StorageAndInventoryTest.excessiveReleaseHasNoPartialChargeOrStockEffects](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** Why no setRemainingKg?
- **Answer:** It could silently erase stock without a release and movement.

### 6. Inheritance

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java)

**Class:** `Farmer`. **Method/member:** `Farmer`. Source excerpt starts at line 6:

```java
public final class Farmer extends Customer {
    public Farmer(String id, String email, String name, AccountStatus status, String phone, String address) {
        // super reuses parent identity/contact validation instead of duplicating fields.
        super(id, email, name, status, phone, address);
```

- **How:** Farmer extends Customer, which extends User, reusing validated common identity.
- **Why:** Only origin validation differs, not the meaning of ownership.
- **Real business purpose:** Separate own-harvest and acquired-lot evidence.
- **Simple viva explanation:** Farmer extends Customer, which extends User, reusing validated common identity.
- **Relevant automated test:** [UserAndProductTest.farmerRequiresOwnHarvestEvidence](../../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java) (passed).
- **Expected viva question:** What is inherited?
- **Answer:** User identity/contact behavior; Farmer overrides its role and request validation.

### 7. Abstraction

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java)

**Class:** `StorageUnit`. **Method/member:** `isCompatible/additionalRate`. Source excerpt starts at line 27:

```java
    public abstract boolean isCompatible(Product product);
    public abstract BigDecimal additionalRate(StorageRate rate);

    protected boolean environmentMatches(Product product, boolean airflow) {
```

- **How:** StorageUnit declares required equipment operations without one universal implementation.
- **Why:** Each storage mode must supply meaningful behavior.
- **Real business purpose:** Use a shared allocation contract.
- **Simple viva explanation:** StorageUnit declares required equipment operations without one universal implementation.
- **Relevant automated test:** [StorageAndInventoryTest.frozenAndRefrigeratedUseConfiguredDistinctModes](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** Why abstract?
- **Answer:** A generic unit cannot choose a real storage mode's compatibility and charges.

### 8. Polymorphism

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO3, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java)

**Class:** `StoragePolymorphismDemo`. **Method/member:** `main`. Source excerpt starts at line 27:

```java
        for (StorageUnit unit : units) {
            StorageRate rate = new StorageRate(DemoData.id("rate-" + unit.getId()), unit.getId(), DemoData.START, BillingPeriod.DAILY,
                    DemoData.number("0.50"), DemoData.number("0.20"), DemoData.number("0.10"));
            // Array and runtime polymorphism: no switch duplicates subtype rules.
```

- **How:** A StorageUnit reference dispatches to its actual subtype.
- **Why:** Avoid a switch that copies every equipment rule.
- **Real business purpose:** Calculate applicable operating costs through one flow.
- **Simple viva explanation:** A StorageUnit reference dispatches to its actual subtype.
- **Relevant automated test:** [BillingAndInvoiceTest.subtypeOverridesSelectOnlyApplicableSurcharge](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** What determines the method executed?
- **Answer:** The object's concrete runtime class.

### 9. Method overloading

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java)

**Class:** `BillingService`. **Method/member:** `estimate`. Source excerpt starts at line 24:

```java
    public BigDecimal estimate(StorageBatch batch, Instant asOf) {
        // Compile-time polymorphism: no extra handling fee is the explicit default.
        return estimate(batch, asOf, BigDecimal.ZERO);
    }
```

- **How:** Two estimate signatures share the same implementation with zero or explicit handling cost.
- **Why:** Make the default explicit while retaining one formula.
- **Real business purpose:** Provide clear cost estimates.
- **Simple viva explanation:** Two estimate signatures share the same implementation with zero or explicit handling cost.
- **Relevant automated test:** [BillingAndInvoiceTest.estimateOverloadsArePureAndExplicit](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Overloading versus overriding?
- **Answer:** Overloads differ in parameters; overrides replace an inherited method.

### 10. Method overriding

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO3, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/ColdStorage.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/ColdStorage.java)

**Class:** `ColdStorage`. **Method/member:** `additionalRate`. Source excerpt starts at line 19:

```java
    public BigDecimal additionalRate(StorageRate rate) {
        // Overriding: this equipment selects its applicable operating-charge component.
        return rate.getEnergyRate();
    }
```

- **How:** ColdStorage overrides the abstract operating-component method to select energy.
- **Why:** Frozen storage has an operating cost unlike general storage.
- **Real business purpose:** Charge the appropriate component.
- **Simple viva explanation:** ColdStorage overrides the abstract operating-component method to select energy.
- **Relevant automated test:** [BillingAndInvoiceTest.subtypeOverridesSelectOnlyApplicableSurcharge](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** What does @Override check?
- **Answer:** The method implements or overrides an existing contract.

### 11. Interfaces

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/local/UnavailableAIProvider.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/local/UnavailableAIProvider.java)

**Class:** `UnavailableAIProvider`. **Method/member:** `recommend`. Source excerpt starts at line 9:

```java
public final class UnavailableAIProvider implements AIProvider {
    @Override
    public AIRecommendation recommend(RecommendationContext context) {
        Objects.requireNonNull(context);
```

- **How:** The local class implements AIProvider and returns explicit provider-unavailable advice.
- **Why:** Keep the domain independent from provider SDKs.
- **Real business purpose:** Handle unavailable AI honestly without changing stock.
- **Simple viva explanation:** The local class implements AIProvider and returns explicit provider-unavailable advice.
- **Relevant automated test:** [PortsAndFileTest.unavailableAiIsExplicitAndCannotMutateItsSnapshot](../../backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java) (passed).
- **Expected viva question:** Is this Gemini?
- **Answer:** No; it is an explicit disabled-provider fallback. Gemini is deferred.

### 12. Scanner class

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StorageConsoleDemo.java)

**Class:** `StorageConsoleDemo`. **Method/member:** `readQuantity/main`. Source excerpt starts at line 30:

```java
        try (Scanner scanner = interactive ? new Scanner(System.in) : new Scanner("400\n")) {
            BigDecimal quantity = readQuantity(scanner);
            WithdrawalRequest request = data.withdrawal("console", quantity.toPlainString(), DemoData.day(3));
            data.inventory.release(DemoData.id("console-release"), request, data.staff, DemoData.day(3));
```

- **How:** Scanner reads lines from interactive input or deterministic sample input.
- **Why:** Demonstrate safe console interaction using real quantity rules.
- **Real business purpose:** Collect a valid withdrawal quantity.
- **Simple viva explanation:** Scanner reads lines from interactive input or deterministic sample input.
- **Relevant automated test:** [PortsAndFileTest.scannerRejectsBadValuesAndReadsRealValidatedQuantity](../../backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java) (passed).
- **Expected viva question:** Does reading input change stock?
- **Answer:** No; only a later validated release changes stock.

### 13. Math class

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ForecastConsoleDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ForecastConsoleDemo.java)

**Class:** `ForecastConsoleDemo`. **Method/member:** `displayRelativeErrorPercent`. Source excerpt starts at line 20:

```java
        return Math.round(Math.abs(relative) * 10000.0) / 100.0;
    }
    public static void main(String[] args) throws IOException {
        System.out.println("SYNTHETIC scenario and local file data; NOT live prices, AI or a production forecast");
```

- **How:** Math.abs and round format an approximate relative percentage.
- **Why:** Separate approximate metrics from exact money.
- **Real business purpose:** Display the difference between synthetic scenario and reference.
- **Simple viva explanation:** Math.abs and round format an approximate relative percentage.
- **Relevant automated test:** [DemoExecutionTest.scenarioDemoLabelsAllSyntheticResultsAndAiFailure](../../backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java) (passed).
- **Expected viva question:** Why not use Math for BDT?
- **Answer:** Money uses BigDecimal; only a nonmonetary display percentage uses double.

### 14. String class

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java)

**Class:** `CsvPriceReader`. **Method/member:** `normalizeMarketName`. Source excerpt starts at line 49:

```java
        return Checks.text(market, "Market").toLowerCase(Locale.ROOT);
    }
}

```

- **How:** strip and lowercase create a stable market comparison key.
- **Why:** Whitespace/case differences should not break fixture matching.
- **Real business purpose:** Select the requested local market records.
- **Simple viva explanation:** strip and lowercase create a stable market comparison key.
- **Relevant automated test:** [PortsAndFileTest.marketInterfaceReadsAndFiltersSyntheticLocalFile](../../backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java) (passed).
- **Expected viva question:** Why Locale.ROOT?
- **Answer:** Normalization should not depend on a machine's display locale.

### 15. Arrays

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java)

**Class:** `StoragePolymorphismDemo`. **Method/member:** `main`. Source excerpt starts at line 15:

```java
        StorageUnit[] units = {
            new GeneralStorage(DemoData.id("general"), DemoData.number("2000"), DemoData.conditions("20", "25", false)),
            new ColdStorage(DemoData.id("frozen"), DemoData.number("2000"), DemoData.conditions("-25", "-18", false)),
            new RefrigeratedStorage(DemoData.id("chilled"), DemoData.number("2000"), DemoData.conditions("2", "8", false)),
```

- **How:** An array holds four actual storage subtype objects.
- **Why:** Provide a compact equipment comparison.
- **Real business purpose:** Inspect compatibility and charges across modes.
- **Simple viva explanation:** An array holds four actual storage subtype objects.
- **Relevant automated test:** [DemoExecutionTest.arrayDemoExecutesAllPolymorphicEquipment](../../backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java) (passed).
- **Expected viva question:** Can an abstract type be the array element type?
- **Answer:** Yes; the actual elements are concrete subclass objects.

### 16. Basic Java I/O

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/util/CsvPriceReader.java)

**Class:** `CsvPriceReader`. **Method/member:** `read`. Source excerpt starts at line 19:

```java
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (!"date,productId,market,priceBdtPerKg,provenance".equals(header)) {
                throw new IOException("Unexpected market fixture header");
```

- **How:** A UTF-8 reader validates a bounded local fixture file.
- **Why:** Read repeatable inputs without live services.
- **Real business purpose:** Provide labeled synthetic market observations.
- **Simple viva explanation:** A UTF-8 reader validates a bounded local fixture file.
- **Relevant automated test:** [PortsAndFileTest.marketInterfaceReadsAndFiltersSyntheticLocalFile](../../backend-java/src/test/java/bd/edu/diu/stockpilot/PortsAndFileTest.java) (passed).
- **Expected viva question:** What closes the reader if parsing fails?
- **Answer:** Try-with-resources closes it automatically.

### 17. Type casting

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/StoragePolymorphismDemo.java)

**Class:** `StoragePolymorphismDemo`. **Method/member:** `main`. Source excerpt starts at line 34:

```java
            if (unit instanceof ColdStorage) {
                // Safe cast for console inspection only; allocation relies on polymorphism.
                ColdStorage frozen = (ColdStorage) unit;
                System.out.println("Configured frozen maximum C: " + frozen.getConditions().getMaximumCelsius());
```

- **How:** The console checks instanceof before an explicit downcast.
- **Why:** Inspect an equipment-specific case without unsafe assumptions.
- **Real business purpose:** Show the configured frozen profile; rules still use polymorphism.
- **Simple viva explanation:** The console checks instanceof before an explicit downcast.
- **Relevant automated test:** [DemoExecutionTest.arrayDemoExecutesAllPolymorphicEquipment](../../backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java) (passed).
- **Expected viva question:** Should authorization depend on this cast?
- **Answer:** No; capabilities and resource checks are separate.

### 18. Super keyword

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Farmer.java)

**Class:** `Farmer`. **Method/member:** `Farmer`. Source excerpt starts at line 9:

```java
        super(id, email, name, status, phone, address);
    }
    @Override
    public Role getRole() { return Role.FARMER; }
```

- **How:** The subclass constructor invokes parent validation.
- **Why:** Reuse common invariant initialization without duplicate fields.
- **Real business purpose:** Construct valid customer identities.
- **Simple viva explanation:** The subclass constructor invokes parent validation.
- **Relevant automated test:** [UserAndProductTest.validFarmerAndTraderHaveDistinctRoles](../../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java) (passed).
- **Expected viva question:** Does super create another independent user?
- **Answer:** No; it initializes the parent portion of the same object.

### 19. Association

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java)

**Class:** `StorageBatch`. **Method/member:** `getOwner`. Source excerpt starts at line 141:

```java
    public Customer getOwner() { return deposit.getRequest().getOwner(); }
    public Product getProduct() { return deposit.getRequest().getProduct(); }
    public Warehouse getWarehouse() { return deposit.getRequest().getWarehouse(); }
    public BigDecimal getRemainingKg() { return remainingKg; }
```

- **How:** getOwner follows deposit to its request's Customer.
- **Why:** Do not confuse product ownership with storage-service ownership.
- **Real business purpose:** Keep identical products from different owners separate.
- **Simple viva explanation:** getOwner follows deposit to its request's Customer.
- **Relevant automated test:** [StorageAndInventoryTest.sameProductForTwoCustomersKeepsSeparateOwnedBatches](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** Who owns the stored goods?
- **Answer:** The request's farmer/trader, never the warehouse operator.

### 20. Aggregation

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/Warehouse.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/Warehouse.java)

**Class:** `Warehouse`. **Method/member:** `attachUnit/detachEmptyUnit`. Source excerpt starts at line 41:

```java
        unit.attachTo(this);
        units.add(unit);
    }
    public synchronized StorageUnit detachEmptyUnit(String unitId) {
```

- **How:** Warehouse attaches an existing unit and can detach it when empty.
- **Why:** Equipment identity outlives facility assignment.
- **Real business purpose:** Reassign empty infrastructure without deleting it.
- **Simple viva explanation:** Warehouse attaches an existing unit and can detach it when empty.
- **Relevant automated test:** [StorageAndInventoryTest.aggregationPreservesDetachedUnitAndBlocksOccupiedDetach](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** What survives detachment?
- **Answer:** The same unit object, its identity and retained history.

### 21. Composition

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoiceItem.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/InvoiceItem.java)

**Class:** `InvoiceItem`. **Method/member:** `InvoiceItem`. Source excerpt starts at line 12:

```java
    InvoiceItem(String id, String invoiceId, String description, BigDecimal amount, StorageCharge charge) {
        this.id = id;
        this.invoiceId = invoiceId;
        this.description = description;
```

- **How:** Only the billing package can construct items; Invoice owns creation/removal and returns immutable lists.
- **Why:** Items cannot be independently shared or reparented.
- **Real business purpose:** Preserve invoice-line ownership and prevent duplicate charges.
- **Simple viva explanation:** Only the billing package can construct items; Invoice owns creation/removal and returns immutable lists.
- **Relevant automated test:** [BillingAndInvoiceTest.sameChargeCannotBelongToTwoInvoices](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Does composition mean delete paid invoices?
- **Answer:** No; only draft items can be removed. Issued history is retained.

### 22. Dependency

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProfitAnalysisService.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProfitAnalysisService.java)

**Class:** `ProfitAnalysisService`. **Method/member:** `scenario/analyze`. Source excerpt starts at line 20:

```java
        // Dependency: a forecast is used during this call, not stored or owned by this service.
        if (!forecast.getProductId().equals(batch.getProduct().getId()) || batch.getRemainingKg().signum() == 0
                || forecast.getTargetDate().isAfter(batch.getExpiresOn())) {
            throw new IllegalArgumentException("Scenario needs matching product, remaining stock and target within shelf life");
```

- **How:** The analysis call uses a PriceForecast parameter without retaining it.
- **Why:** Use forecast facts without owning their lifetime.
- **Real business purpose:** Compute a deterministic labeled financial scenario.
- **Simple viva explanation:** The analysis call uses a PriceForecast parameter without retaining it.
- **Relevant automated test:** [SalesAndProfitTest.forecastDependencyIsASeparatedSyntheticScenario](../../backend-java/src/test/java/bd/edu/diu/stockpilot/SalesAndProfitTest.java) (passed).
- **Expected viva question:** Does the service store a forecast field?
- **Answer:** No; it uses the supplied immutable forecast during the call.

### 23. Exception handling

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java)

**Class:** `ExceptionAndFileDemo`. **Method/member:** `main`. Source excerpt starts at line 17:

```java
        } catch (InsufficientStockException error) {
            message = "Expected rejection: " + error.getMessage() + "; remaining kg=" + data.batch.getRemainingKg();
            System.out.println(message);
        } finally {
```

- **How:** The console catches a specific domain failure, explains it, and reports completion in finally.
- **Why:** Failures should remain understandable and visible.
- **Real business purpose:** Reject excessive withdrawals without corrupting inventory.
- **Simple viva explanation:** The console catches a specific domain failure, explains it, and reports completion in finally.
- **Relevant automated test:** [DemoExecutionTest.exceptionDemoPreservesStockAndPerformsRealFileIo](../../backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java) (passed).
- **Expected viva question:** Why catch a specific exception?
- **Answer:** It distinguishes an expected stock failure from unrelated defects.

### 24. UML class modeling

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/User.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/User.java)

**Class:** `User`. **Method/member:** `User/getRole/canPerform`. Source excerpt starts at line 9:

```java
public abstract class User {
    private final String id;
    private final String email;
    private String displayName;
```

- **How:** Canonical UML records actual members, visibility and hierarchy from Java source.
- **Why:** Make collaborations explainable to the teacher.
- **Real business purpose:** Document how roles and inventory objects interact.
- **Simple viva explanation:** Canonical UML records actual members, visibility and hierarchy from Java source.
- **Relevant automated test:** [UserAndProductTest.staffManagerAndAdminCapabilitiesDiffer](../../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java) (passed).
- **Expected viva question:** What does a hollow triangle show?
- **Answer:** Generalization toward the superclass, or dashed realization toward an interface.

### 25. UML to Java code conversion

**Syllabus reference:** Official; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO1, CLO2, CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/GeneralStorage.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/GeneralStorage.java)

**Class:** `GeneralStorage`. **Method/member:** `isCompatible/additionalRate`. Source excerpt starts at line 8:

```java
public final class GeneralStorage extends StorageUnit {
    public GeneralStorage(String id, BigDecimal capacityKg, StorageConditions conditions) {
        super(id, capacityKg, conditions);
        if (conditions.hasAirflow() != false) { throw new IllegalArgumentException("Airflow configuration does not match storage mode"); }
```

- **How:** The approved abstract storage model is translated into explicit extends and overridden methods.
- **Why:** Keep the implemented design traceable to UML.
- **Real business purpose:** Preserve equipment-specific behavior in readable Java.
- **Simple viva explanation:** The approved abstract storage model is translated into explicit extends and overridden methods.
- **Relevant automated test:** [BillingAndInvoiceTest.subtypeOverridesSelectOnlyApplicableSurcharge](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** How is conversion checked?
- **Answer:** Source inheritance/methods are compared with UML, then behavior is tested.

### 26. Constructor overloading

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java)

**Class:** `StorageRate`. **Method/member:** `StorageRate`. Source excerpt starts at line 23:

```java
        this(id, unitId, from, period, base, energy, ventilation, "BDT");
    }
    public StorageRate(String id, String unitId, Instant from, BillingPeriod period,
                       BigDecimal base, BigDecimal energy, BigDecimal ventilation, String currency) {
```

- **How:** The default BDT constructor delegates to the explicit currency constructor.
- **Why:** One path validates both creation forms.
- **Real business purpose:** Make initial-currency defaults clear.
- **Simple viva explanation:** The default BDT constructor delegates to the explicit currency constructor.
- **Relevant automated test:** [BillingAndInvoiceTest.constructorOverloadsProduceEquivalentBdtTerms](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Does this duplicate validation?
- **Answer:** No; this delegates to the full constructor.

### 27. Abstract classes and abstract methods

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO3.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Customer.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/Customer.java)

**Class:** `Customer`. **Method/member:** `validateStorageRequest`. Source excerpt starts at line 29:

```java
    public abstract void validateStorageRequest(StorageRequest request);
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
}
```

- **How:** Customer shares profile behavior but requires concrete origin validation.
- **Why:** A generic customer cannot choose farmer/trader evidence.
- **Real business purpose:** Avoid meaningless customer instances.
- **Simple viva explanation:** Customer shares profile behavior but requires concrete origin validation.
- **Relevant automated test:** [UserAndProductTest.traderRequiresSupplierLotInsteadOfHarvest](../../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java) (passed).
- **Expected viva question:** Can Customer be instantiated?
- **Answer:** No; instantiate Farmer or Trader.

### 28. Compile-time polymorphism

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/service/BillingService.java)

**Class:** `BillingService`. **Method/member:** `estimate`. Source excerpt starts at line 26:

```java
        return estimate(batch, asOf, BigDecimal.ZERO);
    }
    public BigDecimal estimate(StorageBatch batch, Instant asOf, BigDecimal handlingCost) {
        Checks.instant(asOf);
```

- **How:** The compiler selects an overload from the argument list.
- **Why:** Make optional handling cost explicit.
- **Real business purpose:** Offer readable cost-estimate calls.
- **Simple viva explanation:** The compiler selects an overload from the argument list.
- **Relevant automated test:** [BillingAndInvoiceTest.estimateOverloadsArePureAndExplicit](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** What selects an overload?
- **Answer:** The compile-time parameter types and argument count.

### 29. Runtime polymorphism

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO3, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java)

**Class:** `StorageUnit`. **Method/member:** `effectiveRate`. Source excerpt starts at line 43:

```java
        return rate.getBaseRate().add(additionalRate(rate));
    }

    public synchronized void registerRate(StorageRate rate) {
```

- **How:** additionalRate dispatches to the concrete unit.
- **Why:** Keep shared financial arithmetic independent of mode selection.
- **Real business purpose:** Use correct energy or ventilation charges.
- **Simple viva explanation:** additionalRate dispatches to the concrete unit.
- **Relevant automated test:** [BillingAndInvoiceTest.subtypeOverridesSelectOnlyApplicableSurcharge](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Is this a large switch?
- **Answer:** No; each concrete unit overrides its own behavior.

### 30. Access modifiers

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageBatch.java)

**Class:** `StorageBatch`. **Method/member:** `StorageBatch/getRemainingKg`. Source excerpt starts at line 21:

```java
    private BigDecimal remainingKg;
    private BigDecimal remainingInitialCost;
    private BigDecimal remainingStorageCost = new BigDecimal("0.00");
    private Instant billedUntil;
```

- **How:** Private balance and package-level batch construction restrict mutation.
- **Why:** Allocation and validation must precede usable inventory.
- **Real business purpose:** Prevent unallocated or freely editable batches.
- **Simple viva explanation:** Private balance and package-level batch construction restrict mutation.
- **Relevant automated test:** [StorageAndInventoryTest.excessiveReleaseHasNoPartialChargeOrStockEffects](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** Why is the batch constructor not public?
- **Answer:** A unit creates it only after compatibility and capacity checks.

### 31. This keyword

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java)

**Class:** `StorageRate`. **Method/member:** `StorageRate`. Source excerpt starts at line 27:

```java
        this.id = Checks.id(id);
        this.unitId = Checks.id(unitId);
        this.effectiveFrom = Checks.instant(from);
        this.period = Objects.requireNonNull(period);
```

- **How:** this assigns instance fields and delegates the default constructor.
- **Why:** Distinguish parameters from state and share validation.
- **Real business purpose:** Build correct immutable rate snapshots.
- **Simple viva explanation:** this assigns instance fields and delegates the default constructor.
- **Relevant automated test:** [BillingAndInvoiceTest.constructorOverloadsProduceEquivalentBdtTerms](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** What does this(...) mean?
- **Answer:** Call another constructor on the same object.

### 32. Try, catch, finally, throw, and throws

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/demo/ExceptionAndFileDemo.java)

**Class:** `ExceptionAndFileDemo`. **Method/member:** `main`. Source excerpt starts at line 10:

```java
    public static void main(String[] args) throws IOException {
        System.out.println("SYNTHETIC ExceptionAndFileDemo");
        DemoData data = new DemoData();
        String message;
```

- **How:** Demo handles stock errors with try/catch/finally; domain throws; file I/O declares throws IOException.
- **Why:** Separate expected business failures from checked file failures.
- **Real business purpose:** Explain rejection and propagate unexpected I/O failure.
- **Simple viva explanation:** Demo handles stock errors with try/catch/finally; domain throws; file I/O declares throws IOException.
- **Relevant automated test:** [DemoExecutionTest.exceptionDemoPreservesStockAndPerformsRealFileIo](../../backend-java/src/test/java/bd/edu/diu/stockpilot/DemoExecutionTest.java) (passed).
- **Expected viva question:** Why not catch generic Exception?
- **Answer:** That would hide unrelated programming and I/O errors.

### 33. Custom exceptions using inheritance

**Syllabus reference:** Related; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO3, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientStockException.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/exception/InsufficientStockException.java)

**Class:** `InsufficientStockException`. **Method/member:** `InsufficientStockException`. Source excerpt starts at line 4:

```java
public final class InsufficientStockException extends StockPilotException {
    public InsufficientStockException(String message) { super(message); }
}

```

- **How:** Specific domain exception extends the shared runtime-exception family and calls super(message).
- **Why:** Express a useful business failure type.
- **Real business purpose:** Tell callers why a release cannot proceed.
- **Simple viva explanation:** Specific domain exception extends the shared runtime-exception family and calls super(message).
- **Relevant automated test:** [StorageAndInventoryTest.excessiveReleaseHasNoPartialChargeOrStockEffects](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** Why a custom exception?
- **Answer:** Insufficient stock is more meaningful than a generic failure.

### 34. Collections

**Syllabus reference:** Supplementary; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/Invoice.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/Invoice.java)

**Class:** `Invoice`. **Method/member:** `getItems`. Source excerpt starts at line 113:

```java
    public List<InvoiceItem> getItems() { return List.copyOf(items); }
    public List<InvoicePayment> getPayments() { return List.copyOf(payments); }
}

```

- **How:** Lists retain owned items and expose immutable copies.
- **Why:** Callers cannot mutate internal aggregate collections.
- **Real business purpose:** Protect invoice contents.
- **Simple viva explanation:** Lists retain owned items and expose immutable copies.
- **Relevant automated test:** [BillingAndInvoiceTest.invoiceCompositionAndPaymentBalancesAreControlled](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Why use this feature here?
- **Answer:** Callers cannot mutate internal aggregate collections.

### 35. Generics

**Syllabus reference:** Supplementary; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/storage/StorageUnit.java)

**Class:** `StorageUnit`. **Method/member:** `batches/getBatches`. Source excerpt starts at line 17:

```java
    private final List<StorageBatch> batches = new ArrayList<>();
    private final List<StorageRate> rates = new ArrayList<>();

    protected StorageUnit(String id, BigDecimal capacityKg, StorageConditions conditions) {
```

- **How:** List<StorageBatch> gives compile-time element type safety.
- **Why:** Avoid casts and mixed record types in inventory.
- **Real business purpose:** Keep the unit's occupancy inputs typed.
- **Simple viva explanation:** List<StorageBatch> gives compile-time element type safety.
- **Relevant automated test:** [StorageAndInventoryTest.validDepositPreservesOwnerAndUsesCapacity](../../backend-java/src/test/java/bd/edu/diu/stockpilot/StorageAndInventoryTest.java) (passed).
- **Expected viva question:** Why use this feature here?
- **Answer:** Avoid casts and mixed record types in inventory.

### 36. Enums

**Syllabus reference:** Supplementary; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/BillingPeriod.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/enums/BillingPeriod.java)

**Class:** `BillingPeriod`. **Method/member:** `BillingPeriod/getSeconds`. Source excerpt starts at line 4:

```java
    DAILY(86400), MONTHLY_30_DAY(2592000);
    private final long seconds;
    BillingPeriod(long seconds) { this.seconds = seconds; }
    public long getSeconds() { return seconds; }
```

- **How:** Named periods carry the exact approved duration seconds.
- **Why:** Avoid ambiguous period strings and month-length guesses.
- **Real business purpose:** Calculate reproducible billing.
- **Simple viva explanation:** Named periods carry the exact approved duration seconds.
- **Relevant automated test:** [BillingAndInvoiceTest.monthlyMeansThirtyElapsedDays](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Why use this feature here?
- **Answer:** Avoid ambiguous period strings and month-length guesses.

### 37. Static

**Syllabus reference:** Supplementary; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/util/DecimalCodec.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/util/DecimalCodec.java)

**Class:** `DecimalCodec`. **Method/member:** `toPaisa`. Source excerpt starts at line 13:

```java
    public static long toPaisa(BigDecimal bdt) {
        return Checks.money(bdt).movePointRight(2).longValueExact();
    }
    public static long toRateMicros(BigDecimal rate) {
```

- **How:** A pure stateless conversion can be called without a service instance.
- **Why:** There is no per-object conversion state.
- **Real business purpose:** Encode money exactly without database access.
- **Simple viva explanation:** A pure stateless conversion can be called without a service instance.
- **Relevant automated test:** [UserAndProductTest.quantitiesAndPersistenceConversionsAreExact](../../backend-java/src/test/java/bd/edu/diu/stockpilot/UserAndProductTest.java) (passed).
- **Expected viva question:** Why use this feature here?
- **Answer:** There is no per-object conversion state.

### 38. Final

**Syllabus reference:** Supplementary; supplied course record / matching topic in the matrix. **Status:** implemented and verified by executed core tests. **CLO:** CLO2, CLO4.

**Java source:** [backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java](../../backend-java/src/main/java/bd/edu/diu/stockpilot/domain/billing/StorageRate.java)

**Class:** `StorageRate`. **Method/member:** `rate fields`. Source excerpt starts at line 15:

```java
    private final BigDecimal baseRate;
    private final BigDecimal energyRate;
    private final BigDecimal ventilationRate;
    private final String currency;
```

- **How:** Final fields and no setters keep accepted rate terms immutable.
- **Why:** Later rate changes must not alter existing charges.
- **Real business purpose:** Preserve billing history.
- **Simple viva explanation:** Final fields and no setters keep accepted rate terms immutable.
- **Relevant automated test:** [BillingAndInvoiceTest.rateChangesAffectNewIntakesNotOldSnapshot](../../backend-java/src/test/java/bd/edu/diu/stockpilot/BillingAndInvoiceTest.java) (passed).
- **Expected viva question:** Why use this feature here?
- **Answer:** Later rate changes must not alter existing charges.

## CLO evidence and final limits

| CLO | Verified core evidence |
| --- | --- |
| CLO1 | Real class catalog, exact member visibility, owner/batch association, unit aggregation and invoice composition |
| CLO2 | Explicit readable Java, validated constructors, meaningful exceptions, actual Scanner/array/String/Math/file examples |
| CLO3 | User/storage inheritance, super, overridden methods, runtime subtype dispatch and three interface implementations |
| CLO4 | Capacity/stock invariants, rate-snapshot interval billing, release-linked sales and deterministic profit tests |

No production security, database transaction, live market, baseline statistical forecasting, LLM or Swing capability is claimed. [UML](UML_CLASS_DIAGRAM.md), [class catalog](JAVA_CLASS_EXPLANATION.md), [business explanations](BUSINESS_LOGIC_EXPLANATION.md), [viva](VIVA_QUESTIONS_AND_ANSWERS.md) and [presentation guide](PRESENTATION_GUIDE.md) describe the same implemented core.

## Phase07 concise implementation evidence (full regression pending)

Invoice composition and financial polymorphism are reused by BatchDomainLoader/BillingApplicationService: real StorageBatch.closeCharge and Invoice.addStorageCharge/addHandlingCharge/issue/recordPayment create and validate composed items, pinned-rate segments and balances. Reconstruction maps persisted charge IDs to transient domain objects without changing historical database identities. The repository interface isolates parameterized SQLite; RecordedOperations provides atomic authorization/audit/idempotency. QualityMonitoringService reuses QualityInspection and recordQuality; QualityRiskPolicy is plain Java configured-rule assessment with explicit insufficient-data/unvalidated labels. Observations never deduct stock; physical disposal is not approved.

Business purpose: bill exact storage time once, collect manual receipts without overpayment and alert authorized users without claiming scientific predictions. Viva: “Why not update an invoice total directly?” Answer: Invoice owns its items/payments, Java derives balances, and immutable SQL rows retain history. BillingMonitoringTest (eight passing focused methods) covers rounding/snapshots, duplicate billing, concurrent payments, rollback, ownership and non-deducting observations. Original217 regression methods were preserved but not rerun; complete UML/catalog reconciliation remains Phase13.

Exact new source paths:
- backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/StorageOperationsController.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/StorageOperationsRequests.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/BatchDomainLoader.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/BillingApplicationService.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/QualityMonitoringService.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/QualityRiskPolicy.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/RecordedOperations.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/config/StorageOperationsConfiguration.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcStorageOperationsRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/repository/StorageOperationsRepository.java

## Phase08 concise implementation evidence - full regression pending

Concepts reused: encapsulation (StorageBatch.withdraw/withdrawForSale owns quantity/cost mutation), association (WithdrawalRequest links owner batch; SalesTransaction links StockRelease), composition (Invoice.addStorageCharge owns exclusive items), dependency (ProfitAnalysisService.analyze(SalesTransaction)), and interface abstraction (ReleaseSalesRepository implemented by JdbcReleaseSalesRepository). WithdrawalSalesService.request/decide/release/intent/sell coordinates these actual classes inside RecordedOperations transactions; BatchDomainLoader.batch reconstructs evidence without framework imports, persistence setters or reflection in the 74-file core. Explicit constructor injection separates persistence from Java business behavior. Purpose comments identify domain dependency and old-quantity billing responsibilities.

Why/business purpose: release only approved owned stock, bill elapsed storage once, conserve quantity/residual costs across partial operations, and calculate actual release-linked profit. Simple viva explanation: "A request asks permission; only a physical release changes stock. A later sale consumes that release's eligible quantity/costs, so stock is not deducted twice." Question: "Why close storage before reducing quantity?" Answer: "The elapsed interval stored the old quantity; future intervals use the reduced balance." Question: "Why leave final profit blank when handling is unallocated?" Answer: "An owner fee exists but assigning it repeatedly to sales would invent policy and double count."

Focused evidence: WithdrawalSalesTest.partialThenFullReleasePreservesCapacitySegmentsAndInvoiceClaims, saleAllocatesResidualCostsWithoutReducingStockAgain, concurrentAndDuplicateReleasesHaveOnePhysicalEffect, ownerConfirmedDirectSaleIsAtomicAndCannotBypassRelease, authorizationAndRequestTransitionsProtectCustomerFinancialData, auditFailureRollsBackReleaseBillingMovementAndReceipt, issuedBillingIsNotChargedAgainAndHandlingUncertaintyIsExplicit, populatedV005UpgradePreservesFinancialAndInventoryHistory and httpWithdrawalToSaleEnforcesCsrfVersionAndDtoAllowlist. Nine focused methods passed; 225 prior methods and all 38 academic records remain preserved. Java21 runtime, GUI/rubric decision, full regression and comprehensive Phase13 documentation remain pending.

Exact new source inventory:

- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/WithdrawalSalesService.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/application/operations/StaleBatchException.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/repository/ReleaseSalesRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcReleaseSalesRepository.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/WithdrawalSalesController.java
- backend-java/src/main/java/bd/edu/diu/stockpilot/api/dto/WithdrawalSalesRequests.java


## UI/UX V2 supporting boundary (supplementary reuse)

- **Concepts:** interface abstraction, polymorphism, encapsulation and constructor injection. No new syllabus-compliance claim.
- **Sources/methods:** `backend-java/src/main/java/bd/edu/diu/stockpilot/repository/WorkspaceLookup.java` (`WorkspaceLookup.find`), `backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/persistence/JdbcWorkspaceLookup.java` (`JdbcWorkspaceLookup.find`, `@Override`) and `backend-java/src/main/java/bd/edu/diu/stockpilot/application/account/WorkspaceLookupService.java` (constructor, `find`). Private final dependencies keep wiring controlled; the service calls the interface while JDBC implements parameterized, bounded queries.
- **Purpose:** let users choose understandable product/customer/stock names without entering internal IDs. Current account and resource permissions still apply; the controller returns only authorized IDs and display labels. Domain business rules remain unchanged.
- **Viva:** “The interface states what names can be looked up; the JDBC class provides how. The service verifies the current account before calling it.” Q: Why inject an interface? A: It separates authorization coordination from SQL and permits another adapter. Q: Does a displayed label grant access? A: No; every business operation independently checks permission.
- **Evidence:** `WorkspaceLookupTest` verifies owned resources, unrelated-owner denial, administrator private-stock exclusion, assignment revocation, anonymous denial and bounded HTTP responses (2 focused tests passed). Existing academic/core evidence remains unchanged.

HTTP source: `backend-java/src/main/java/bd/edu/diu/stockpilot/api/controller/WorkspaceLookupController.java` (`find`) delegates to the service; it owns no business rules.

V6 supplementary evidence (no new syllabus sign-off): inheritance/polymorphism/overriding in `backend-java/src/main/java/bd/edu/diu/stockpilot/domain/user/MarketAdministrator.java` (`getRole`, `canPerform`) expresses market authority without system/finance authority. Encapsulation/composition in `service/demo/SeedCleanupPlanner.java` (`Record`, `Plan`, `plan`) models provenance and dependency retention for safe maintenance; shared `service/market/MarketPriceReportingService.java` reuses the `repository/MarketReportingRepository.java` interface for web/native transactions and throws `MarketReportingException` on unauthorized actions. `service/market/MarketPriceSelection.java` (`movement`) keeps precise price-change calculations in Java. Paths in this paragraph after the first are relative to `backend-java/src/main/java/bd/edu/diu/stockpilot/`.
Purpose/viva: “A market administrator is a user with market responsibilities; repository implementations change persistence while Java permissions stay shared.” Why not inherit SystemAdmin? Its account/warehouse powers are inappropriate. Why preserve linked seed records? Removing their history would damage owner-created work. Why keep sources separate? A generated demonstration price must not become an actual observation. Focused evidence: `integration/V6MarketUpgradeTest.java` and Android `com/almamun252/stockpilotai/V6MarketTest.java` (under the respective test roots); verification status is recorded in DEVELOPMENT_PROGRESS.md.

V7 reuses the market repository abstraction. `backend-java/src/main/java/bd/edu/diu/stockpilot/infrastructure/market/SqlMarketReportingRepository.java` (`decorate`) exposes the stable image key to both persistence adapters. Viva question: Why keep the image key separate from the product name? A translation or rename can change what the user sees without breaking the image association. `V7CatalogPresentationTest` and Android `V7PresentationTest` verify this presentation boundary. The core Java evidence is unchanged.

V8 reuses the reporting repository interface for both platforms. The `MarketPriceReportingService.preview` method and native/web adapters call shared row validation, and `discardDraft` checks the reporting scope and draft owner before writing an audit entry. Viva question: Why validate preview and final submission in the same Java service? A report may change between preview and confirmation, so confirmation rechecks authorization and data before persisting. Focused evidence is in `V8MarketReviewTest` and the V8 browser journey.

### V9 repository interface and encapsulation

`OwnedStorageRepository.assignedWarehouses` exposes scoped warehouse reads. `JdbcOwnedStorageRepository.assignedWarehouses` implements the parameterized read, and `OwnedInventoryService.workspace` asks for it only after checking the current role. The interface keeps SQL out of the application service. In a viva, explain why using a repository implementation does not make its records visible to every caller. The service checks the role, and the query checks the account's assignments.

### V10 shared booking behavior

In backend-java/src/main/java/bd/edu/diu/stockpilot/service/BookingTerms.java, the constructor validates quantity, date, duration and storage type. The quote method composes StorageUnit, StorageRate and BillingService. The transferCost method calls OwnedStock.sell on an allocation model to reproduce the domain rounding rule while the persistence adapters record a transfer. In a viva, explain why preliminary consent does not reserve a warehouse unit, and why the final deposit must atomically reduce the source quantity. Booking plans record intent, while the existing inventory transaction records the physical movement.

### V11 registration costs and validation

In backend-java/src/main/java/bd/edu/diu/stockpilot/service/RegistrationCosts.java, the constructor validates the cost components, totalKnown totals known amounts, and confirmedComplete requires explicit values when the user declares a complete breakdown. Both applications reuse this class. In a viva, explain why a blank cost cannot be treated as an expense of zero and why recording a partial cost must preserve the known amounts.

### V12 interfaces and encapsulation

In backend-java/src/main/java/bd/edu/diu/stockpilot/service/ProductConversation.java, the constructor receives ContextLoader, Storage and Provider implementations. The send method validates the owner and the fixed stock binding before requesting an answer. The same orchestration runs with Spring and JDBC on web and private SQLite on Android. In a viva, explain how changing the storage adapter leaves ownership and message rules in one place, and why provider text cannot set a Java evidence value.

### V12.1 shared provider policy

In backend-java/src/main/java/bd/edu/diu/stockpilot/service/GeminiModels.java, discover receives a page-fetching function from the web or Android transport. Both use the same credential and model rules. In a viva, explain why listing a model and generating a response are separate checks.

### V12.2 portable conversation guard

ProductConversation.otherCrop uses Unicode letter and mark categories on both platforms. In a viva, explain why a desktop Java test may miss a runtime portability problem and how keeping explicit boundaries preserves crop-name checks.

### V12.3 focused conversation evidence

ProductConversation.Focus tells the web and Android ContextLoader implementations which details to retrieve. ConversationPrompt.payload preserves message roles for Gemini. In a viva, explain why chat output may select an evidence label while Java remains responsible for the displayed figures.
