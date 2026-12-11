package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.application.owned.*;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.owned.ProductCareGuide;
import bd.edu.diu.stockpilot.infrastructure.ai.AISettings;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
final class OwnedStorageV3Test {
    private Phase12Fixture fixture;
    private OwnedInventoryService inventory;
    private WarehouseBusinessService business;
    private OwnedAnalysisService analysis;
    @BeforeAll void setup() throws Exception {
        fixture=new Phase12Fixture();
        assertEquals(9,fixture.jdbc.queryForObject("SELECT MAX(version) FROM schema_migrations",Integer.class));
        new SchemaMigrationRunner(fixture.jdbc.getDataSource(),true,10).migrate();
        assertEquals(1,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM storage_batches",Integer.class));
        assertTrue(fixture.jdbc.queryForList("PRAGMA foreign_key_check").isEmpty());
        var context=fixture.server.context;
        inventory=context.getBean(OwnedInventoryService.class);business=context.getBean(WarehouseBusinessService.class);analysis=context.getBean(OwnedAnalysisService.class);
        business.grant(fixture.server.adminId,fixture.warehouse,Map.of("ownerId",fixture.manager),fixture.key());
    }
    @AfterAll void close() { if(fixture!=null) fixture.close(); }
    private String place(String capacity) {
        var data=fields("name","Synthetic home "+fixture.key(),"storageType","HOME","environment","UNKNOWN","ventilation","UNKNOWN","active",true,"dailyExpenseBdt","2.00");
        if(capacity!=null)data.put("capacityKg",capacity);
        return inventory.saveLocation(fixture.owner,null,data,fixture.key()).get("id").toString();
    }
    private Map<String,Object> stockInput(String location) { return fields("productId",fixture.product,"locationId",location,"origin","OWN_HARVEST","originOn",fixture.today.minusDays(2).toString(),"storedOn",fixture.today.minusDays(1).toString(),"quantityKg","3","acquisitionBdt","100.01","transportBdt","0","handlingBdt","0","costsComplete",true,"condition","NORMAL"); }
    private String stock() { return inventory.register(fixture.owner,stockInput(place(null)),fixture.key()).get("id").toString(); }
    private Map<String,Object> sale(String quantity) { return fields("quantityKg",quantity,"priceBdtPerKg","100","transportBdt","0","handlingBdt","0","otherBdt","0","soldOn",fixture.today.toString()); }
    @Test void unknownMeasurementsAndOwnedLocationAuthorization() {
        String location=place(null);var row=fixture.server.context.getBean(OwnedStorageRepository.class).location(location);assertNull(row.get("capacity_grams"));assertNull(row.get("temperature_centi"));assertNull(row.get("humidity_centi"));
        var command=stockInput(location);inventory.register(fixture.owner,command,fixture.key());
        assertThrows(AccountException.class,()->inventory.saveLocation(fixture.owner,location,fields("name","Synthetic closed","storageType","HOME","environment","UNKNOWN","ventilation","UNKNOWN","active",false),fixture.key()));
        assertThrows(AccountException.class,()->inventory.saveLocation(fixture.manager,location,fields("name","Synthetic","storageType","HOME","environment","UNKNOWN","ventilation","UNKNOWN","active",true),fixture.key()));
        assertThrows(IllegalArgumentException.class,()->inventory.saveLocation(fixture.owner,null,fields("name","Synthetic","storageType","HOME","environment","UNKNOWN","ventilation","UNKNOWN","active",true,"humidityPercent","101"),fixture.key()));
    }
    @Test void registrationIsAtomicBoundedAndIdempotent() {
        String location=place("3");var body=stockInput(location);String key=fixture.key();var first=inventory.register(fixture.owner,body,key);var replay=inventory.register(fixture.owner,body,key);assertEquals(first.get("id"),replay.get("id"));
        assertThrows(AccountException.class,()->inventory.register(fixture.owner,body,fixture.key()));
        assertThrows(AccountException.class,()->inventory.detail(fixture.manager,first.get("id").toString()));
        assertThrows(AccountException.class,()->inventory.sell(fixture.owner,fixture.batch,sale("1"),fixture.key()));
    }
    @Test void partialFinalAndDuplicateSalesConservePaisa() {
        String stock=stock(),key=fixture.key();inventory.sell(fixture.owner,stock,sale("1"),key);inventory.sell(fixture.owner,stock,sale("1"),key);
        assertEquals(2000L,number(inventory.detail(fixture.owner,stock),"remaining_grams"));
        assertThrows(AccountException.class,()->inventory.sell(fixture.owner,stock,sale("2"),key));
        inventory.sell(fixture.owner,stock,sale("2"),fixture.key());
        assertEquals(0L,number(inventory.detail(fixture.owner,stock),"remaining_grams"));
        assertEquals(10001L,fixture.jdbc.queryForObject("SELECT SUM(allocated_cost_paisa) FROM owned_sales WHERE stock_id=?",Long.class,stock));
        assertEquals(19999L,fixture.jdbc.queryForObject("SELECT SUM(profit_paisa) FROM owned_sales WHERE stock_id=?",Long.class,stock));
        assertEquals(3,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM owned_movements WHERE stock_id=?",Integer.class,stock));
        assertThrows(IllegalArgumentException.class,()->inventory.sell(fixture.owner,stock,sale("1"),fixture.key()));
    }
    @Test void concurrentSalesCannotOversell() throws Exception {
        String stock=stock();var executor=Executors.newFixedThreadPool(2);
        try { List<Future<Boolean>> calls=new ArrayList<>();for(int i=0;i<2;i++)calls.add(executor.submit(()->{try{inventory.sell(fixture.owner,stock,sale("2"),fixture.key());return true;}catch(IllegalArgumentException ex){return false;}}));int successes=0;for(var call:calls)if(call.get())successes++;assertEquals(1,successes);assertEquals(1000L,number(inventory.detail(fixture.owner,stock),"remaining_grams")); } finally {executor.shutdownNow();}
    }
    @Test void unknownCostsDoNotBecomeProfitAndConditionHistoryRemains() {
        var body=stockInput(place(null));body.remove("acquisitionBdt");body.put("costsComplete",false);String stock=inventory.register(fixture.owner,body,fixture.key()).get("id").toString();
        inventory.condition(fixture.owner,stock,Map.of("condition","SPOILAGE","notes","Synthetic visible spoilage"),fixture.key());assertThrows(AccountException.class,()->inventory.sell(fixture.owner,stock,sale("1"),fixture.key()));
        inventory.condition(fixture.owner,stock,Map.of("condition","NORMAL","notes","Synthetic new physical inspection"),fixture.key());inventory.sell(fixture.owner,stock,sale("1"),fixture.key());
        assertNull(fixture.jdbc.queryForMap("SELECT profit_paisa FROM owned_sales WHERE stock_id=?",stock).get("profit_paisa"));
        assertEquals(3,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM owned_conditions WHERE stock_id=?",Integer.class,stock));
    }
    @Test void ownershipAndCombinedOccupancyProtectCustomerStockAndBusinessAccounts() {
        assertThrows(AccountException.class,()->business.summary(fixture.owner,fixture.warehouse));assertThrows(AccountException.class,()->business.summary(fixture.staff,fixture.warehouse));
        var data=stockInput(null);data.remove("locationId");data.put("unitId",fixture.unit);data.put("quantityKg","990");
        String owned=inventory.register(fixture.manager,data,fixture.key()).get("id").toString();
        assertEquals(0,new BigDecimal("1000").compareTo(fixture.server.context.getBean(CatalogRepository.class).unit(fixture.unit).getOccupiedKg()));
        assertThrows(AccountException.class,()->inventory.register(fixture.manager,data,fixture.key()));
        assertThrows(AccountException.class,()->inventory.detail(fixture.manager,stock()));
        inventory.sell(fixture.manager,owned,sale("990"),fixture.key());
        assertEquals(0,new BigDecimal("10").compareTo(fixture.server.context.getBean(CatalogRepository.class).unit(fixture.unit).getOccupiedKg()));
        var before=business.summary(fixture.manager,fixture.warehouse);business.expense(fixture.manager,fixture.warehouse,Map.of("category","ELECTRICITY","amountBdt","25.50","spentOn",fixture.today.toString()),fixture.key());var after=business.summary(fixture.manager,fixture.warehouse);
        assertEquals(new BigDecimal(before.get("recordedOperatingExpensesBdt").toString()).add(new BigDecimal("25.50")),new BigDecimal(after.get("recordedOperatingExpensesBdt").toString()));
        assertEquals(before.get("receivedStoragePaymentsBdt"),after.get("receivedStoragePaymentsBdt"));
        assertEquals(10000L,fixture.jdbc.queryForObject("SELECT remaining_grams FROM storage_batches WHERE id=?",Long.class,fixture.batch));
    }
    @Test void javaForecastProjectionAndMarketComparisonsKeepUnknownsExplicit() {
        fixture.history();String stock=stock();var input=fields("marketId",fixture.marketId,"quantityKg","1","transportBdt","0","handlingBdt","0","otherBdt","0");var projection=analysis.project(fixture.owner,stock,input,fixture.key());
        assertEquals("LINEAR_REGRESSION",projection.get("algorithm"));assertNotNull(projection.get("forecastPriceBdtPerKg"));assertNotNull(projection.get("sellLaterProfitBdt"));assertEquals("HOLD",projection.get("action"));
        var location=new bd.edu.diu.stockpilot.api.dto.MarketRequests.Location();location.setName("Synthetic second bazaar");location.setDistrict("Synthetic");location.setLocation("Synthetic");String market=fixture.market.createLocation(fixture.server.adminId,location,fixture.key()).get("id").toString();var observation=fixture.observation(fixture.today,"60",DataProvenance.ACTUAL);observation.setMarketId(market);fixture.market.create(fixture.server.adminId,observation,fixture.key());
        var result=analysis.compareMarkets(fixture.owner,stock,fields("quantityKg","1","markets",List.of(Map.of("marketId",fixture.marketId,"transportBdt","0","handlingBdt","0","otherBdt","0"),Map.of("marketId",market,"transportBdt","50","handlingBdt","0","otherBdt","0"))),fixture.key());assertEquals(fixture.marketId,result.get("bestMarketId"));
        var incomplete=analysis.compareMarkets(fixture.owner,stock,fields("quantityKg","1","markets",List.of(Map.of("marketId",fixture.marketId),Map.of("marketId",market))),fixture.key());assertNull(incomplete.get("bestMarketId"));
    }
    @Test void aiUnavailableKeepsRegistrationHistoryAndFinancesAvailable() {
        String stock=stock();var care=fixture.server.context.getBean(ProductCareService.class);fixture.credentials.remove(fixture.owner);
        var result=care.generate(fixture.owner,"OWNED",stock,Map.of("language","bn","purpose","CARE"),fixture.key());assertEquals("UNAVAILABLE",result.get("status"));assertNull(result.get("guide"));assertFalse(care.history(fixture.owner,"OWNED",stock).isEmpty());inventory.sell(fixture.owner,stock,sale("1"),fixture.key());
        assertThrows(AccountException.class,()->care.history(fixture.manager,"OWNED",stock));assertEquals(0,fixture.stub.calls.get());
    }
    @Test void expenseAttestationAndStorageComparisonAreExplicitAndAuditable() {
        var body=stockInput(place(null));body.remove("acquisitionBdt");body.put("costsComplete",false);String stock=inventory.register(fixture.owner,body,fixture.key()).get("id").toString();
        assertThrows(IllegalArgumentException.class,()->inventory.attestCosts(fixture.owner,stock,Map.of("allApplicableCostsRecorded",true,"reason","Synthetic confirmation"),fixture.key()));
        inventory.expense(fixture.owner,stock,Map.of("category","PRODUCTION","amountBdt","30","paid",false,"spentOn",fixture.today.toString()),fixture.key());
        inventory.attestCosts(fixture.owner,stock,Map.of("allApplicableCostsRecorded",true,"reason","Synthetic all applicable remaining-stock costs recorded"),fixture.key());
        var result=inventory.sell(fixture.owner,stock,sale("1"),fixture.key());assertEquals("90.00",result.get("realizedProfitBdt"));assertEquals("30.00",result.get("outstandingExpenseBdt"));
        String location=place("100");var comparison=analysis.compareStorage(fixture.owner,fields("productId",fixture.product,"locationId",location,"unitId",fixture.unit,"quantityKg","1","days","7","personalTransportBdt","0","warehouseTransportBdt","0"),fixture.key());assertEquals("14.00",comparison.get("personalEstimateBdt"));assertNotNull(comparison.get("warehouseStorageAndTransportEstimateBdt"));assertNotNull(comparison.get("projectionId"));
        var alerts=fixture.server.context.getBean(OwnedAlertsService.class);String unknown=stock();inventory.condition(fixture.owner,unknown,Map.of("condition","UNKNOWN","reviewOn",fixture.today.toString()),fixture.key());int first=alerts.evaluate(fixture.owner).size();assertEquals(first,alerts.evaluate(fixture.owner).size());
    }
    @Test void warehouseOwnerCanManageOnlyActiveOwnAssignedUnits() {
        var catalog=fixture.catalog;
        var created=catalog.saveUnit(fixture.manager,null,"SYNTHETIC-OWNER-UNIT",StorageType.GENERAL,new BigDecimal("100"),fixture.warehouse,BigDecimal.ZERO,new BigDecimal("20"),false,true,fixture.key());
        catalog.saveUnit(fixture.manager,created.getDomain().getId(),"SYNTHETIC-OWNER-UNIT",StorageType.GENERAL,new BigDecimal("120"),fixture.warehouse,BigDecimal.ZERO,new BigDecimal("20"),false,true,fixture.key());
        assertThrows(AccountException.class,()->catalog.saveUnit(fixture.manager,created.getDomain().getId(),"SYNTHETIC-OWNER-UNIT",StorageType.GENERAL,new BigDecimal("120"),fixture.warehouse,BigDecimal.ZERO,new BigDecimal("20"),false,false,fixture.key()));
        assertThrows(AccountException.class,()->catalog.saveUnit(fixture.staff,null,"NOT-AUTHORIZED",StorageType.GENERAL,new BigDecimal("100"),fixture.warehouse,BigDecimal.ZERO,new BigDecimal("20"),false,true,fixture.key()));
        assertThrows(AccountException.class,()->business.grant(fixture.manager,fixture.warehouse,Map.of("ownerId",fixture.manager),fixture.key()));
    }
    @Test void ownedProductSummarySeparatesRegisteredStockAndUnknownProfit() {
        var before=inventory.productSummary(fixture.owner);String own=stock();inventory.sell(fixture.owner,own,sale("1"),fixture.key());var after=inventory.productSummary(fixture.owner);
        assertEquals(new BigDecimal(before.get("remainingQuantityKg").toString()).add(new BigDecimal("2.000")),new BigDecimal(after.get("remainingQuantityKg").toString()));
        assertEquals(new BigDecimal(before.get("salesRevenueBdt").toString()).add(new BigDecimal("100.00")),new BigDecimal(after.get("salesRevenueBdt").toString()));
        assertEquals(10000L,fixture.jdbc.queryForObject("SELECT remaining_grams FROM storage_batches WHERE id=?",Long.class,fixture.batch));
    }
    @Test void missingSaleQuantityIsAValidationErrorWithoutMutation() {
        String stock=stock();var body=sale("1");body.remove("quantityKg");assertThrows(IllegalArgumentException.class,()->inventory.sell(fixture.owner,stock,body,fixture.key()));assertEquals("3.000",inventory.detail(fixture.owner,stock).get("quantityKg"));
    }
    private Map<String,Object> guide() {
        return fields("duration","Conditional range; check actual condition","items",List.of(Map.of("topic","ENVIRONMENT","text","Review the actual storage environment."),Map.of("topic","TEMPERATURE","text","Measure temperature if possible."),Map.of("topic","HUMIDITY","text","Check for excess moisture."),Map.of("topic","VENTILATION","text","Check ventilation where appropriate."),Map.of("topic","INSPECTION","text","Inspect reported changes before deciding.")),"uncertainty",List.of("Unverified suggestions; obtain qualified local advice."));
    }
    @Test void controlledCareProviderValidationCacheAndPrivacy() {
        String stock=stock();AtomicInteger calls=new AtomicInteger();var c=fixture.server.context;
        fixture.credentials.save(fixture.owner,"synthetic-care-test-key-not-real");
        var care=new ProductCareService(inventory,business,c.getBean(OwnedStorageRepository.class),fixture.accounts,c.getBean(CatalogRepository.class),fixture.intake,c.getBean(StorageOperationsRepository.class),c.getBean(AdvisorRepository.class),fixture.credentials,c.getBean(AISettings.class),settings->(context,language,purpose)->{calls.incrementAndGet();assertFalse(context.toString().contains("@"));assertFalse(context.toString().contains("password"));return guide();},c.getBean(TransactionTemplate.class),c.getBean(RecordedOperations.class),c.getBean(JsonMapper.class),c.getBean(Clock.class));
        try {
            var first=care.generate(fixture.owner,"OWNED",stock,Map.of("language","en","purpose","CARE"),fixture.key());assertEquals("GENERATED",first.get("status"));assertEquals("UNAVAILABLE",((Map<?,?>)first.get("guide")).get("duration"));
            var second=care.generate(fixture.owner,"OWNED",stock,Map.of("language","en","purpose","CARE"),fixture.key());assertEquals(first.get("id"),second.get("id"));assertEquals(1,calls.get());
            var bad=guide();bad.put("items",List.of(Map.of("topic","CARE","text","Use formalin"),Map.of("topic","CARE","text","Synthetic"),Map.of("topic","CARE","text","Synthetic"),Map.of("topic","CARE","text","Synthetic"),Map.of("topic","CARE","text","Synthetic")));assertThrows(IllegalArgumentException.class,()->new ProductCareGuide(bad,true,false));
            inventory.condition(fixture.owner,stock,Map.of("condition","EXCESS_MOISTURE"),fixture.key());care.generate(fixture.owner,"OWNED",stock,Map.of("language","en","purpose","CARE"),fixture.key());assertEquals(2,calls.get());
            assertEquals(0,fixture.stub.calls.get());
        } finally {fixture.credentials.remove(fixture.owner);}
    }
    @Test void authenticatedHttpRequiresCsrfAndRejectsUnknownFields() throws Exception {
        var client=fixture.server.new Client();assertEquals(401,client.get("/v3/locations").statusCode());
        var email=fixture.jdbc.queryForObject("SELECT email FROM users WHERE id=?",String.class,fixture.owner);assertEquals(200,client.login(email,HttpTestServer.TEST_PASSWORD).statusCode());
        assertEquals(403,client.request("POST","/v3/stocks",Map.of(),false,null,fixture.key()).statusCode());
        assertEquals(400,client.mutate("POST","/v3/stocks",Map.of("unsafeQuantityOverride",true)).statusCode());
        assertEquals(200,client.get("/v3/locations").statusCode());
    }
}
