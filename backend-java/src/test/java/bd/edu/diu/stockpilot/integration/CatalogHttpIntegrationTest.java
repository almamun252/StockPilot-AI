package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.repository.CatalogRepository;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogHttpIntegrationTest {
    private HttpTestServer server;
    private HttpTestServer.Client admin;
    private HttpTestServer.Client manager;
    private String managerId;
    private String warehouseId;
    @BeforeAll void start() throws Exception {
        server=new HttpTestServer();
        admin=server.client(); assertEquals(200,admin.login("admin@example.invalid",HttpTestServer.TEST_PASSWORD).statusCode());
        var user=server.context.getBean(AccountService.class).createPrivileged(server.adminId,
                email(),HttpTestServer.TEST_PASSWORD,"Synthetic manager",Role.WAREHOUSE_MANAGER);
        managerId=user.getId(); manager=server.client();
        assertEquals(200,manager.login(user.getEmail(),HttpTestServer.TEST_PASSWORD).statusCode());
        warehouseId=post("/warehouses",warehouseBody(managerId),"id");
    }
    @AfterAll void stop() { if (server!=null) { server.close(); } }
    private String email() { return UUID.randomUUID()+"@example.invalid"; }
    private String id() { return UUID.randomUUID().toString(); }
    private Map<String,Object> categoryBody() { return new HashMap<>(Map.of("name","Synthetic-"+id(),"description","Synthetic fixture","active",true)); }
    private Map<String,Object> warehouseBody(String operator) {
        return new HashMap<>(Map.of("operatorId",operator,"name","Synthetic warehouse","location","Synthetic location","description","Synthetic fixture","active",true));
    }
    private Map<String,Object> productBody(String category) {
        return new HashMap<>(Map.of("name","Synthetic product-"+id(),"categoryId",category,"description","Synthetic settings",
                "measurementUnit","KG","shelfLifeDays",20,"minimumCelsius","0.00","maximumCelsius","30.00",
                "requiresAirflow",false,"allowedStorageTypes",List.of("GENERAL","REFRIGERATED"),"active",true));
    }
    private Map<String,Object> unitBody(String type) {
        Map<String,Object> body=new HashMap<>();
        body.put("code","SYN-"+id()); body.put("storageType",type); body.put("capacityKg","1000.000");
        body.put("warehouseId",warehouseId); body.put("minimumCelsius",type.equals("COLD") ? "-20.00" : "5.00");
        body.put("maximumCelsius",type.equals("COLD") ? "-10.00" : "10.00");
        body.put("hasAirflow",type.equals("VENTILATED")); body.put("active",true); return body;
    }
    private Map<String,Object> rateBody(Instant from) {
        return new HashMap<>(Map.of("effectiveFrom",from.toString(),"period","DAILY","baseRate","0.100001",
                "energyRate","0.020000","ventilationRate","0.030000"));
    }
    private String post(String path,Object body,String field) throws Exception {
        HttpResponse<String> response=admin.mutate("POST",path,body);
        assertEquals(201,response.statusCode(),response.body());
        return server.json.readTree(response.body()).get(field).asText();
    }
    private String category() throws Exception { return post("/product-categories",categoryBody(),"id"); }
    private String product() throws Exception { return post("/products",productBody(category()),"id"); }
    private String unit(String type) throws Exception { return post("/storage-units",unitBody(type),"id"); }
    private void status(String path,boolean active) throws Exception {
        HttpResponse<String> response=admin.mutate("POST",path+"/status",Map.of("active",active));
        assertEquals(200,response.statusCode(),response.body());
    }
    private HttpTestServer.Client customer(Role role) throws Exception {
        AccountService accounts=server.context.getBean(AccountService.class);
        var user=accounts.register(email(),HttpTestServer.TEST_PASSWORD,"Synthetic customer",role,"Synthetic","Synthetic");
        accounts.changeStatus(server.adminId,user.getId(),AccountStatus.ACTIVE,"Synthetic activation",id());
        var client=server.client(); assertEquals(200,client.login(user.getEmail(),HttpTestServer.TEST_PASSWORD).statusCode()); return client;
    }
    @Test void validCategoryIsPersisted() throws Exception {
        String id=category(); assertEquals(200,admin.get("/product-categories/"+id).statusCode());
        assertNotNull(server.context.getBean(CatalogRepository.class).category(id).getDomain());
    }
    @Test void duplicateCategoryIgnoresCaseAndWhitespace() throws Exception {
        Map<String,Object> body=categoryBody(); post("/product-categories",body,"id");
        body.put("name"," "+body.get("name").toString().toUpperCase(Locale.ROOT)+" ");
        assertEquals(409,admin.mutate("POST","/product-categories",body).statusCode());
    }
    @Test void categoryUpdatePreservesIdentity() throws Exception {
        String id=category(); Map<String,Object> body=categoryBody();
        assertEquals(200,admin.mutate("PUT","/product-categories/"+id,body).statusCode());
        assertEquals(body.get("name"),server.json.readTree(admin.get("/product-categories/"+id).body()).get("name").asText());
    }
    @Test void categoryStatusRetainsProductReferences() throws Exception {
        String category=category(); String product=post("/products",productBody(category),"id");
        status("/product-categories/"+category,false);
        assertEquals(category,server.context.getBean(CatalogRepository.class).product(product).getDomain().getCategory().getId());
        assertEquals(404,customer(Role.FARMER).get("/products/"+product).statusCode());
    }
    @Test void categorySearchPaginationAndSortAreBounded() throws Exception {
        Map<String,Object> body=categoryBody(); String id=post("/product-categories",body,"id");
        var result=server.json.readTree(admin.get("/product-categories?q="+body.get("name")+"&size=1&sort=name").body());
        assertEquals(1,result.get("items").size()); assertEquals(id,result.get("items").get(0).get("id").asText());
        assertEquals(400,admin.get("/product-categories?size=101").statusCode());
        assertEquals(400,admin.get("/product-categories?sort=password_hash").statusCode());
    }
    @Test void categoryHierarchyIsNotAccepted() throws Exception {
        Map<String,Object> body=categoryBody(); body.put("parentId",id());
        assertEquals(400,admin.mutate("POST","/product-categories",body).statusCode());
    }
    @Test void validProductPersistsDomainConditionsAndModes() throws Exception {
        String id=product(); var model=server.context.getBean(CatalogRepository.class).product(id).getDomain();
        assertEquals(new BigDecimal("0.00"),model.getRequirements().getMinimumCelsius()); assertTrue(model.allows(StorageType.GENERAL));
        assertFalse(model.allows(StorageType.COLD));
    }
    @Test void productRejectsMissingCategory() throws Exception {
        assertEquals(404,admin.mutate("POST","/products",productBody(id())).statusCode());
    }
    @Test void duplicateProductInSameCategoryIsRejected() throws Exception {
        var body=productBody(category()); post("/products",body,"id");
        assertEquals(409,admin.mutate("POST","/products",body).statusCode());
    }
    @Test void invalidTemperatureRangeIsRejected() throws Exception {
        var body=productBody(category()); body.put("minimumCelsius","31.00");
        assertEquals(400,admin.mutate("POST","/products",body).statusCode());
    }
    @Test void excessiveTemperaturePrecisionReturnsSafe400() throws Exception {
        var body=productBody(category()); body.put("minimumCelsius","0.001");
        assertEquals(400,admin.mutate("POST","/products",body).statusCode());
    }
    @Test void unsupportedMeasurementUnitIsRejected() throws Exception {
        var body=productBody(category()); body.put("measurementUnit","LITRE");
        assertEquals(400,admin.mutate("POST","/products",body).statusCode());
    }
    @Test void emptyOrNullStorageModeIsRejected() throws Exception {
        var body=productBody(category()); body.put("allowedStorageTypes",List.of());
        assertEquals(400,admin.mutate("POST","/products",body).statusCode());
        body.put("allowedStorageTypes",Arrays.asList((Object)null));
        assertEquals(400,admin.mutate("POST","/products",body).statusCode());
    }
    @Test void productCannotActivateUnderInactiveCategory() throws Exception {
        String c=category(); status("/product-categories/"+c,false);
        assertEquals(409,admin.mutate("POST","/products",productBody(c)).statusCode());
    }
    @Test void productSearchAndStorageCategoryFiltersWork() throws Exception {
        String c=category(); String p=post("/products",productBody(c),"id");
        var result=server.json.readTree(admin.get("/products?categoryId="+c+"&storageType=GENERAL").body());
        assertEquals(p,result.get("items").get(0).get("id").asText());
        assertEquals(0,server.json.readTree(admin.get("/products?categoryId="+c+"&storageType=COLD").body()).get("total").asInt());
    }
    @Test void productUpdateAndStatusArePersistent() throws Exception {
        String c=category(); var body=productBody(c); String p=post("/products",body,"id");
        body.put("name","Updated synthetic "+id()); assertEquals(200,admin.mutate("PUT","/products/"+p,body).statusCode());
        status("/products/"+p,false); assertFalse(server.context.getBean(CatalogRepository.class).product(p).isActive());
        status("/products/"+p,true);
    }
    @Test void productCreationNeverCreatesInventory() throws Exception {
        product(); JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class);
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM sqlite_schema WHERE type='table' AND name IN ('storage_batches','stock_deposits','storage_requests')",Integer.class));
    }
    @Test void warehouseCreationPersistsAssociationAndOperator() throws Exception {
        String w=post("/warehouses",warehouseBody(managerId),"id");
        assertTrue(server.context.getBean(CatalogRepository.class).assigned(w,managerId));
        assertEquals(managerId,server.context.getBean(CatalogRepository.class).warehouse(w).getDomain().getOperatorId());
    }
    @Test void warehouseUpdatePreservesOperatorIdentity() throws Exception {
        String w=post("/warehouses",warehouseBody(managerId),"id"); var body=warehouseBody(managerId);
        body.put("name","Updated warehouse"); assertEquals(200,admin.mutate("PUT","/warehouses/"+w,body).statusCode());
        body.put("operatorId",server.adminId); assertEquals(409,admin.mutate("PUT","/warehouses/"+w,body).statusCode());
    }
    @Test void productOwnerCannotBecomeWarehouseOperator() throws Exception {
        AccountService accounts=server.context.getBean(AccountService.class);
        var farmer=accounts.register(email(),HttpTestServer.TEST_PASSWORD,"Synthetic",Role.FARMER,"Synthetic","Synthetic");
        accounts.changeStatus(server.adminId,farmer.getId(),AccountStatus.ACTIVE,"Synthetic",id());
        assertEquals(409,admin.mutate("POST","/warehouses",warehouseBody(farmer.getId())).statusCode());
    }
    @Test void warehouseCapacityIsSumOfRealEmptyUnits() throws Exception {
        String w=post("/warehouses",warehouseBody(managerId),"id");
        var body=unitBody("GENERAL"); body.put("warehouseId",w); post("/storage-units",body,"id");
        body.put("code","SYN-"+id()); body.put("capacityKg","250.123"); post("/storage-units",body,"id");
        var result=server.json.readTree(admin.get("/warehouses/"+w+"/capacity").body());
        assertEquals("1250.123",result.get("capacityKg").asText()); assertEquals("0.000",result.get("occupiedCapacityKg").asText());
        assertEquals(2,server.json.readTree(admin.get("/warehouses/"+w+"/storage-units").body()).get("total").asInt());
    }
    @Test void inactiveWarehouseIsHiddenFromCustomers() throws Exception {
        String w=post("/warehouses",warehouseBody(managerId),"id"); status("/warehouses/"+w,false);
        assertEquals(404,customer(Role.TRADER).get("/warehouses/"+w).statusCode());
        assertEquals(200,admin.get("/warehouses/"+w).statusCode());
    }
    @Test void invalidWarehouseInformationReturns400() throws Exception {
        var body=warehouseBody(managerId); body.put("location","");
        assertEquals(400,admin.mutate("POST","/warehouses",body).statusCode());
    }
    @Test void allFourStorageSubtypesAreRestored() throws Exception {
        String[] names={"GENERAL","COLD","REFRIGERATED","VENTILATED"};
        Class<?>[] classes={GeneralStorage.class,ColdStorage.class,RefrigeratedStorage.class,VentilatedStorage.class};
        for (int index=0;index<names.length;index++) {
            String id=unit(names[index]); assertInstanceOf(classes[index],server.context.getBean(CatalogRepository.class).unit(id).getDomain());
        }
    }
    @Test void invalidEquipmentConditionsAreRejected() throws Exception {
        var body=unitBody("COLD"); body.put("maximumCelsius","0.00");
        assertEquals(400,admin.mutate("POST","/storage-units",body).statusCode());
        body=unitBody("GENERAL"); body.put("hasAirflow",true);
        assertEquals(400,admin.mutate("POST","/storage-units",body).statusCode());
    }
    @Test void unitCapacityRejectsZeroNegativeAndExcessPrecision() throws Exception {
        for (String value:List.of("0","-1","0.0001","1000000001.000")) {
            var body=unitBody("GENERAL"); body.put("capacityKg",value);
            assertEquals(400,admin.mutate("POST","/storage-units",body).statusCode());
        }
    }
    @Test void unitCapacityCanChangeWhileEmpty() throws Exception {
        var body=unitBody("GENERAL"); String id=post("/storage-units",body,"id");
        body.put("capacityKg","1.000"); assertEquals(200,admin.mutate("PUT","/storage-units/"+id,body).statusCode());
        assertEquals(new BigDecimal("1.000"),server.context.getBean(CatalogRepository.class).unit(id).getDomain().getCapacityKg());
    }
    @Test void duplicateUnitCodeIsRejected() throws Exception {
        var body=unitBody("GENERAL"); post("/storage-units",body,"id");
        body.put("code",body.get("code").toString().toLowerCase(Locale.ROOT));
        assertEquals(409,admin.mutate("POST","/storage-units",body).statusCode());
    }
    @Test void unitTypeCannotBeChangedByUpdate() throws Exception {
        var body=unitBody("GENERAL"); String id=post("/storage-units",body,"id"); body.put("storageType","REFRIGERATED");
        assertEquals(409,admin.mutate("PUT","/storage-units/"+id,body).statusCode());
    }
    @Test void emptyUnitCanBeDetachedAndReassignedWithoutDeletion() throws Exception {
        String id=unit("GENERAL");
        var detach=new HashMap<String,Object>(); detach.put("warehouseId",null);
        assertEquals(200,admin.mutate("POST","/storage-units/"+id+"/assignment",detach).statusCode());
        assertNull(server.context.getBean(CatalogRepository.class).unit(id).getWarehouseId());
        assertEquals(200,admin.mutate("POST","/storage-units/"+id+"/assignment",Map.of("warehouseId",warehouseId)).statusCode());
    }
    @Test void assignmentRejectsUnknownAndInactiveWarehouse() throws Exception {
        String id=unit("GENERAL");
        assertEquals(404,admin.mutate("POST","/storage-units/"+id+"/assignment",Map.of("warehouseId",id())).statusCode());
        String w=post("/warehouses",warehouseBody(managerId),"id"); status("/warehouses/"+w,false);
        assertEquals(409,admin.mutate("POST","/storage-units/"+id+"/assignment",Map.of("warehouseId",w)).statusCode());
    }
    @Test void unitFiltersAndStatusWork() throws Exception {
        String id=unit("VENTILATED");
        assertEquals(200,admin.get("/storage-units?warehouseId="+warehouseId+"&storageType=VENTILATED&sort=capacityKg").statusCode());
        status("/storage-units/"+id,false); assertFalse(server.context.getBean(CatalogRepository.class).unit(id).isActive());
    }
    @Test void compatibilityUsesDomainPolymorphismWithoutAllocation() throws Exception {
        String p=product(); String u=unit("GENERAL");
        var result=server.json.readTree(customer(Role.FARMER).get("/storage-units/"+u+"/compatibility?productId="+p).body());
        assertTrue(result.get("compatible").asBoolean()); assertFalse(result.get("allocationPerformed").asBoolean());
        String cold=unit("COLD");
        assertFalse(server.json.readTree(admin.get("/storage-units/"+cold+"/compatibility?productId="+p).body()).get("compatible").asBoolean());
    }
    @Test void assignedManagerCanAddImmutableEffectiveDatedRates() throws Exception {
        String u=unit("REFRIGERATED"); Instant first=Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        assertEquals(201,manager.mutate("POST","/storage-units/"+u+"/rates",rateBody(first)).statusCode());
        var later=rateBody(first.plusSeconds(3600)); later.put("period","MONTHLY_30_DAY");
        assertEquals(201,manager.mutate("POST","/storage-units/"+u+"/rates",later).statusCode());
        var current=server.json.readTree(admin.get("/storage-units/"+u+"/rates/current?at="+first).body());
        assertEquals("0.120001",current.get("effectiveRate").asText());
        assertEquals(2,server.json.readTree(admin.get("/storage-units/"+u+"/rates").body()).size());
        assertEquals(404,admin.get("/storage-units/"+u+"/rates/current?at=2020-01-01T00:00:00Z").statusCode());
    }
    @Test void ratesCannotBeBackdatedOrDuplicateStart() throws Exception {
        String u=unit("GENERAL"); var body=rateBody(Instant.now().plusSeconds(120).truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        assertEquals(201,manager.mutate("POST","/storage-units/"+u+"/rates",body).statusCode());
        assertEquals(409,manager.mutate("POST","/storage-units/"+u+"/rates",body).statusCode());
        assertEquals(409,manager.mutate("POST","/storage-units/"+u+"/rates",rateBody(Instant.parse("2020-01-01T00:00:00Z"))).statusCode());
    }
    @Test void invalidRateScaleAndNegativeValueAreRejected() throws Exception {
        String u=unit("GENERAL"); var body=rateBody(Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        body.put("baseRate","0.0000001"); assertEquals(400,manager.mutate("POST","/storage-units/"+u+"/rates",body).statusCode());
        body.put("baseRate","-1"); assertEquals(400,manager.mutate("POST","/storage-units/"+u+"/rates",body).statusCode());
    }
    @Test void rateHistoryCannotBeUpdatedOrDeletedEvenBySql() throws Exception {
        String u=unit("GENERAL"); manager.mutate("POST","/storage-units/"+u+"/rates",rateBody(Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)));
        JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("DELETE FROM storage_rates WHERE storage_unit_id=?",u));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("UPDATE storage_rates SET base_micros_per_kg=0 WHERE storage_unit_id=?",u));
    }
    @Test void unassignedManagerCannotModifyRates() throws Exception {
        String w=post("/warehouses",warehouseBody(server.adminId),"id");
        var body=unitBody("GENERAL"); body.put("warehouseId",w); String u=post("/storage-units",body,"id");
        assertEquals(403,manager.mutate("POST","/storage-units/"+u+"/rates",rateBody(Instant.now().plusSeconds(60))).statusCode());
    }
    @Test void revokedAssignmentImmediatelyRemovesRatePermission() throws Exception {
        String w=post("/warehouses",warehouseBody(managerId),"id");
        var body=unitBody("GENERAL"); body.put("warehouseId",w); String u=post("/storage-units",body,"id");
        assertEquals(204,admin.mutate("DELETE","/warehouses/"+w+"/assignments/"+managerId,null).statusCode());
        assertEquals(403,manager.mutate("POST","/storage-units/"+u+"/rates",rateBody(Instant.now().plusSeconds(60))).statusCode());
    }
    @Test void managerCannotModifyCatalogOrAssignUsers() throws Exception {
        assertEquals(403,manager.mutate("POST","/product-categories",categoryBody()).statusCode());
        assertEquals(403,manager.mutate("POST","/warehouses/"+warehouseId+"/assignments",Map.of("userId",managerId)).statusCode());
    }
    @Test void staffCannotManageInfrastructureOrRates() throws Exception {
        var user=server.context.getBean(AccountService.class).createPrivileged(server.adminId,email(),HttpTestServer.TEST_PASSWORD,"Synthetic staff",Role.WAREHOUSE_STAFF);
        var client=server.client(); client.login(user.getEmail(),HttpTestServer.TEST_PASSWORD);
        assertEquals(403,client.mutate("POST","/storage-units",unitBody("GENERAL")).statusCode());
        String u=unit("GENERAL"); assertEquals(403,client.mutate("POST","/storage-units/"+u+"/rates",rateBody(Instant.now().plusSeconds(60))).statusCode());
    }
    @Test void customersReadButCannotModifyManagementData() throws Exception {
        for (Role role:List.of(Role.FARMER,Role.TRADER)) {
            var client=customer(role); assertEquals(200,client.get("/products").statusCode());
            assertEquals(403,client.mutate("POST","/products",productBody(category())).statusCode());
            assertEquals(403,client.mutate("POST","/warehouses",warehouseBody(managerId)).statusCode());
        }
    }
    @Test void anonymousManagementRequestsRequireAuthentication() throws Exception {
        for (String path:List.of("/products","/product-categories","/warehouses","/storage-units")) {
            assertEquals(401,server.client().get(path).statusCode());
        }
    }
    @Test void managementWritesRequireCsrfAndIdempotency() throws Exception {
        assertEquals(403,admin.request("POST","/product-categories",categoryBody(),false,null,id()).statusCode());
        assertEquals(428,admin.request("POST","/product-categories",categoryBody(),true,null,null).statusCode());
    }
    @Test void idempotentReplayDoesNotDuplicateAndChangedPayloadConflicts() throws Exception {
        String key=id(); var body=categoryBody();
        var first=admin.request("POST","/product-categories",body,true,null,key);
        var second=admin.request("POST","/product-categories",body,true,null,key);
        assertEquals(201,first.statusCode()); assertEquals(first.body(),second.body());
        body.put("name","Different "+id()); assertEquals(409,admin.request("POST","/product-categories",body,true,null,key).statusCode());
    }
    @Test void failedWriteRollsBackAuditAndReceipt() throws Exception {
        JdbcTemplate jdbc=server.context.getBean(JdbcTemplate.class); String key=id();
        var body=categoryBody(); post("/product-categories",body,"id");
        long audits=jdbc.queryForObject("SELECT COUNT(*) FROM audit_events",Long.class);
        assertEquals(409,admin.request("POST","/product-categories",body,true,null,key).statusCode());
        assertEquals(audits,jdbc.queryForObject("SELECT COUNT(*) FROM audit_events",Long.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM idempotency_requests WHERE request_key=?",Integer.class,key));
    }
    @Test void noManagementDeleteRouteDestroysHistory() throws Exception {
        String p=product(); int status=admin.mutate("DELETE","/products/"+p,null).statusCode();
        assertEquals(405,status); assertEquals(200,admin.get("/products/"+p).statusCode());
    }
}
