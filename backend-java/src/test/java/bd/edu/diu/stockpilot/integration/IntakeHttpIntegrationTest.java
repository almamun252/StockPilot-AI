package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.repository.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.time.*;
import java.net.http.HttpResponse;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IntakeHttpIntegrationTest {
    private IntakeFixture f;
    private HttpTestServer.Client owner,staff,manager;
    @BeforeAll void start() throws Exception { f=new IntakeFixture(); owner=f.client(f.ownerEmail); staff=f.client(f.staffEmail); manager=f.client(f.managerEmail); }
    @AfterAll void stop() { if (f!=null) { f.close(); } }
    private String responseId(HttpResponse<String> response,int expected) {
        assertEquals(expected,response.statusCode(),response.body());
        return f.server.json.readTree(response.body()).get("id").asText();
    }
    @Test void farmerSubmitsOwnRequestWithoutCreatingStock() throws Exception {
        String id=responseId(owner.mutate("POST","/storage-requests",f.requestBody("10.123")),201);
        assertEquals(f.ownerId,f.intake.request(f.ownerId,id).getOwnerId());
        assertEquals(RequestStatus.SUBMITTED,f.intake.request(f.ownerId,id).getStatus());
        assertEquals(0,f.jdbc.queryForObject("SELECT COUNT(*) FROM storage_batches WHERE deposit_id IN (SELECT id FROM stock_deposits WHERE request_id=?)",Integer.class,id));
    }
    @Test void traderRequestUsesItsActualSubtypeRules() throws Exception {
        String email=f.email(); var trader=f.accounts.register(email,HttpTestServer.TEST_PASSWORD,"Synthetic trader",Role.TRADER,"Synthetic","Synthetic");
        f.accounts.changeStatus(f.server.adminId,trader.getId(),AccountStatus.ACTIVE,"Synthetic",f.key());
        var client=f.client(email); var body=f.requestBody("20"); body.remove("harvestOn"); body.put("ownProduce",false); body.put("supplierLotReference","SYN-LOT");
        assertEquals(201,client.mutate("POST","/storage-requests",body).statusCode());
        body.remove("supplierLotReference"); assertEquals(400,client.mutate("POST","/storage-requests",body).statusCode());
    }
    @Test void farmerNeedsOwnProduceAndNonfutureHarvest() throws Exception {
        var body=f.requestBody("20"); body.put("ownProduce",false);
        assertEquals(400,owner.mutate("POST","/storage-requests",body).statusCode());
        body.put("ownProduce",true); body.put("harvestOn","2099-01-01");
        assertEquals(400,owner.mutate("POST","/storage-requests",body).statusCode());
    }
    @Test void invalidQuantitiesAndPrecisionAreRejected() throws Exception {
        for (String value:List.of("0","-1","0.0001","1000000001")) {
            assertEquals(400,owner.mutate("POST","/storage-requests",f.requestBody(value)).statusCode());
        }
    }
    @Test void protectedOwnerStatusAndTimestampFieldsAreRejected() throws Exception {
        for (String field:List.of("ownerId","status","submittedAt","remainingKg")) {
            var body=f.requestBody("20"); body.put(field,f.key());
            assertEquals(400,owner.mutate("POST","/storage-requests",body).statusCode());
        }
    }
    @Test void inactiveProductCannotBeRequested() throws Exception {
        f.catalog.status(f.server.adminId,"product",f.productId,false,f.key());
        try { assertEquals(409,owner.mutate("POST","/storage-requests",f.requestBody("20")).statusCode()); }
        finally { f.catalog.status(f.server.adminId,"product",f.productId,true,f.key()); }
    }
    @Test void inactiveWarehouseCannotBeRequested() throws Exception {
        String w=f.catalog.saveWarehouse(f.server.adminId,null,f.managerId,"Inactive fixture","Synthetic","Synthetic",false,f.key()).getDomain().getId();
        var body=f.requestBody("20"); body.put("warehouseId",w);
        assertEquals(409,owner.mutate("POST","/storage-requests",body).statusCode());
    }
    @Test void duplicateSubmissionKeyReplaysOneRequest() throws Exception {
        String key=f.key(); var body=f.requestBody("20");
        var first=owner.request("POST","/storage-requests",body,true,null,key); var second=owner.request("POST","/storage-requests",body,true,null,key);
        assertEquals(201,first.statusCode()); assertEquals(first.body(),second.body());
        body.put("quantityKg","21"); assertEquals(409,owner.request("POST","/storage-requests",body,true,null,key).statusCode());
    }
    @Test void approvalRequiresPrecedingAcceptedInspection() throws Exception {
        String id=f.submit("20");
        assertEquals(409,manager.mutate("POST","/storage-requests/"+id+"/decision",Map.of("approve",true,"reason","Synthetic")).statusCode());
        assertEquals(201,staff.mutate("POST","/storage-requests/"+id+"/inspections",f.inspectionBody("20",true)).statusCode());
        assertEquals(200,manager.mutate("POST","/storage-requests/"+id+"/decision",Map.of("approve",true,"reason","Synthetic")).statusCode());
    }
    @Test void rejectionAndCancellationAreTerminalAndRetained() throws Exception {
        String rejected=f.submit("20");
        assertEquals(200,manager.mutate("POST","/storage-requests/"+rejected+"/decision",Map.of("approve",false,"reason","Synthetic rejection")).statusCode());
        assertEquals(409,owner.mutate("POST","/storage-requests/"+rejected+"/cancel",Map.of("reason","Synthetic")).statusCode());
        String cancelled=f.submit("20");
        assertEquals(200,owner.mutate("POST","/storage-requests/"+cancelled+"/cancel",Map.of("reason","Synthetic cancellation")).statusCode());
        assertEquals(409,manager.mutate("POST","/storage-requests/"+cancelled+"/decision",Map.of("approve",false,"reason","Synthetic")).statusCode());
    }
    @Test void approvedRequestCanBeCancelledWithoutOccupancy() throws Exception {
        String id=f.approved("20");
        assertEquals(200,owner.mutate("POST","/storage-requests/"+id+"/cancel",Map.of("reason","Synthetic cancellation")).statusCode());
        assertEquals(409,staff.mutate("POST","/deposits",f.depositBody(id,"20")).statusCode());
    }
    @Test void repeatedApprovalWithNewKeyIsRejected() throws Exception {
        String id=f.approved("20");
        assertEquals(409,manager.mutate("POST","/storage-requests/"+id+"/decision",Map.of("approve",true,"reason","Again")).statusCode());
    }
    @Test void rejectedReceiptCannotBeDeposited() throws Exception {
        String id=f.approved("20"); var body=f.inspectionBody("20",false); body.put("notes","Synthetic rejected goods");
        assertEquals(201,staff.mutate("POST","/storage-requests/"+id+"/inspections",body).statusCode());
        assertEquals(409,staff.mutate("POST","/deposits",f.depositBody(id,"20")).statusCode());
    }
    @Test void spoiledGoodsCannotBeAccepted() throws Exception {
        String id=f.submit("20"); var body=f.inspectionBody("20",true); body.put("condition","SPOILED");
        assertEquals(409,staff.mutate("POST","/storage-requests/"+id+"/inspections",body).statusCode());
        body.put("accepted",false); assertEquals(201,staff.mutate("POST","/storage-requests/"+id+"/inspections",body).statusCode());
    }
    @Test void acceptedTemperatureMustMatchConfiguredEnvelope() throws Exception {
        String id=f.submit("20"); var body=f.inspectionBody("20",true); body.put("temperatureCelsius","31");
        assertEquals(409,staff.mutate("POST","/storage-requests/"+id+"/inspections",body).statusCode());
    }
    @Test void actualQuantityMayBeLowerButCannotSilentlyExceedRequest() throws Exception {
        String id=f.submit("20");
        assertEquals(409,staff.mutate("POST","/storage-requests/"+id+"/inspections",f.inspectionBody("21",true)).statusCode());
        f.intake.inspect(f.staffId,id,new BigDecimal("15"),ProductCondition.GOOD,true,new BigDecimal("8"),"Synthetic short receipt",f.key());
        f.intake.decision(f.managerId,id,true,"Synthetic",f.key());
        var result=staff.mutate("POST","/deposits",f.depositBody(id,"15")); assertEquals(201,result.statusCode(),result.body());
        assertEquals(new BigDecimal("20.000"),f.intake.request(f.ownerId,id).getQuantityKg());
    }
    @Test void postapprovalReceivingConfirmationPreservesApproval() throws Exception {
        String id=f.approved("20"); var result=staff.mutate("POST","/storage-requests/"+id+"/inspections",f.inspectionBody("19",true));
        assertEquals(201,result.statusCode()); assertEquals("RECEIPT",f.server.json.readTree(result.body()).get("stage").asText());
        assertEquals(RequestStatus.APPROVED,f.intake.request(f.ownerId,id).getStatus());
        assertEquals(409,staff.mutate("POST","/deposits",f.depositBody(id,"20")).statusCode());
        assertEquals(201,staff.mutate("POST","/deposits",f.depositBody(id,"19")).statusCode());
    }
    @Test void successfulDepositPreservesOwnershipRateAndBillingActivation() throws Exception {
        String id=f.approved("10.123"); var result=staff.mutate("POST","/deposits",f.depositBody(id,"10.123"));
        String batch=responseId(result,201); var out=f.server.json.readTree(result.body());
        assertEquals(f.ownerId,out.get("ownerId").asText()); assertEquals("10.123",out.get("remainingQuantityKg").asText());
        assertEquals(f.rateId,out.get("rateSnapshot").get("id").asText()); assertEquals("0.123456",out.get("rateSnapshot").get("baseRate").asText());
        assertEquals(out.get("depositedAt"),out.get("billingActiveFrom")); assertEquals(out.get("depositedAt"),out.get("billedUntil"));
        assertEquals("100.01",out.get("initialCostBdt").asText()); assertEquals(0,out.get("version").asLong());
        assertEquals(200,owner.get("/batches/"+batch).statusCode()); assertEquals(RequestStatus.DEPOSITED,f.intake.request(f.ownerId,id).getStatus());
    }
    @Test void depositReplayReturnsSameBatchButDifferentKeyCannotDepositTwice() throws Exception {
        String id=f.approved("10"); String key=f.key(); var body=f.depositBody(id,"10");
        var first=staff.request("POST","/deposits",body,true,null,key); var replay=staff.request("POST","/deposits",body,true,null,key);
        assertEquals(201,first.statusCode(),first.body()); assertEquals(first.body(),replay.body());
        assertEquals(409,staff.mutate("POST","/deposits",body).statusCode());
    }
    @Test void incompatibleUnitAndMissingRateHaveAllocationReasons() throws Exception {
        String id=f.approved("10");
        String wrong=f.catalog.saveUnit(f.server.adminId,null,"VENT-"+f.key(),StorageType.VENTILATED,new BigDecimal("1000"),f.warehouseId,
                new BigDecimal("5"),new BigDecimal("10"),true,true,f.key()).getDomain().getId();
        var allocations=staff.get("/storage-requests/"+id+"/allocations");
        assertEquals(200,allocations.statusCode()); assertTrue(allocations.body().contains("INCOMPATIBLE_STORAGE")); assertTrue(allocations.body().contains("NO_EFFECTIVE_RATE"));
        var body=f.depositBody(id,"10"); body.put("unitId",wrong); assertEquals(409,staff.mutate("POST","/deposits",body).statusCode());
    }
    @Test void insufficientCapacityIsRejectedInsideDeposit() throws Exception {
        String id=f.approved("1001"); var response=staff.mutate("POST","/deposits",f.depositBody(id,"1001"));
        assertEquals(409,response.statusCode()); assertTrue(response.body().contains("INSUFFICIENT_CAPACITY"));
    }
    @Test void inactiveUnitCannotReceiveGoods() throws Exception {
        String id=f.approved("10"); String unit=f.catalog.saveUnit(f.server.adminId,null,"INACTIVE-"+f.key(),StorageType.GENERAL,
                new BigDecimal("100"),f.warehouseId,new BigDecimal("5"),new BigDecimal("10"),false,false,f.key()).getDomain().getId();
        var body=f.depositBody(id,"10"); body.put("unitId",unit);
        assertEquals(409,staff.mutate("POST","/deposits",body).statusCode());
    }
    @Test void distinctBatchesRemainDistinctForSameCustomerAndProduct() throws Exception {
        var one=f.deposit(f.approved("1"),"1"); var two=f.deposit(f.approved("2"),"2");
        assertNotEquals(one.getId(),two.getId()); assertNotEquals(one.getDepositId(),two.getDepositId());
        assertEquals(new BigDecimal("1.000"),f.intake.batch(f.ownerId,one.getId()).getRemainingKg());
    }
    @Test void inventorySearchFiltersAndSummariesAreScoped() throws Exception {
        var b=f.deposit(f.approved("1.234"),"1.234");
        var out=f.server.json.readTree(owner.get("/batches?q="+b.getId()+"&warehouseId="+f.warehouseId+"&productId="+f.productId+"&status=ACTIVE").body());
        assertEquals(1,out.get("total").asLong()); assertEquals(b.getId(),out.get("items").get(0).get("id").asText());
        for (String group:List.of("total","product","warehouse","unit","customer")) {
            assertEquals(200,owner.get("/inventory/summary?group="+group).statusCode());
        }
        var requests=f.server.json.readTree(owner.get("/storage-requests?q="+b.getRequestId()+"&warehouseId="+f.warehouseId+"&productId="+f.productId+"&status=DEPOSITED&from=2026-01-01T00:00:00Z&to=2030-01-01T00:00:00Z").body());
        assertEquals(1,requests.get("total").asLong());
        assertEquals(200,staff.get("/warehouses/"+f.warehouseId+"/inventory").statusCode());
        assertEquals(200,staff.get("/storage-units/"+f.unitId+"/inventory").statusCode());
        assertEquals(400,owner.get("/batches?size=101").statusCode());
        assertEquals(400,owner.get("/storage-requests?status=INVALID").statusCode());
        assertEquals(400,owner.get("/batches?status=INVALID").statusCode());
    }
    @Test void movementAndTransitionHistoryAreReadOnlyAndTraceable() throws Exception {
        String id=f.approved("1"); var b=f.deposit(id,"1");
        var movements=f.server.json.readTree(owner.get("/batches/"+b.getId()+"/movements").body());
        assertEquals(1,movements.get("total").asLong()); String movement=movements.get("items").get(0).get("id").asText();
        assertEquals(200,owner.get("/stock-movements/"+movement).statusCode());
        assertTrue(owner.get("/storage-requests/"+id+"/history").body().contains("DEPOSITED"));
        assertEquals(405,staff.mutate("PUT","/stock-movements/"+movement,Map.of("quantityKg","100")).statusCode());
    }
    @Test void crossCustomerRequestsBatchesDepositsAndMovementsAreHidden() throws Exception {
        String email=f.email(); var other=f.accounts.register(email,HttpTestServer.TEST_PASSWORD,"Synthetic",Role.FARMER,"Synthetic","Synthetic");
        f.accounts.changeStatus(f.server.adminId,other.getId(),AccountStatus.ACTIVE,"Synthetic",f.key()); var client=f.client(email);
        String id=f.approved("1"); var b=f.deposit(id,"1");
        assertEquals(404,client.get("/storage-requests/"+id).statusCode()); assertEquals(404,client.get("/batches/"+b.getId()).statusCode());
        assertEquals(404,client.get("/deposits/"+b.getDepositId()).statusCode());
        assertEquals(0,f.server.json.readTree(client.get("/batches?ownerId="+f.ownerId).body()).get("total").asLong());
        var history=f.server.json.readTree(owner.get("/batches/"+b.getId()+"/movements").body());
        String movement=history.get("items").get(0).get("id").asText();
        assertEquals(404,client.get("/stock-movements/"+movement).statusCode());
    }
    @Test void customerCannotApproveInspectOrDeposit() throws Exception {
        String id=f.submit("1");
        assertEquals(403,owner.mutate("POST","/storage-requests/"+id+"/decision",Map.of("approve",true,"reason","Synthetic")).statusCode());
        assertEquals(403,owner.mutate("POST","/storage-requests/"+id+"/inspections",f.inspectionBody("1",true)).statusCode());
        assertEquals(403,owner.mutate("POST","/deposits",f.depositBody(id,"1")).statusCode());
    }
    @Test void staffCannotApproveAndSystemAdminHasNoPrivateStockDefaultAccess() throws Exception {
        String id=f.submit("1");
        assertEquals(403,staff.mutate("POST","/storage-requests/"+id+"/decision",Map.of("approve",true,"reason","Synthetic")).statusCode());
        var admin=f.client("admin@example.invalid");
        assertEquals(403,admin.get("/batches").statusCode()); assertEquals(404,admin.get("/storage-requests/"+id).statusCode());
    }
    @Test void unassignedOperatorCannotReadOrOperateOtherWarehouse() throws Exception {
        String email=f.email(); f.accounts.createPrivileged(f.server.adminId,email,HttpTestServer.TEST_PASSWORD,"Synthetic other manager",Role.WAREHOUSE_MANAGER);
        var client=f.client(email); String id=f.submit("1");
        assertEquals(404,client.get("/storage-requests/"+id).statusCode());
        assertEquals(403,client.get("/warehouses/"+f.warehouseId+"/inventory").statusCode());
        assertEquals(403,client.mutate("POST","/storage-requests/"+id+"/decision",Map.of("approve",false,"reason","Synthetic")).statusCode());
    }
    @Test void directQuantityEditingAndMissingSecurityHeadersAreRejected() throws Exception {
        var b=f.deposit(f.approved("1"),"1");
        assertEquals(405,staff.mutate("PATCH","/batches/"+b.getId(),Map.of("remainingQuantityKg","0")).statusCode());
        assertEquals(403,owner.request("POST","/storage-requests",f.requestBody("1"),false,null,f.key()).statusCode());
        assertEquals(428,owner.request("POST","/storage-requests",f.requestBody("1"),true,null,null).statusCode());
        assertEquals(401,f.server.client().get("/batches").statusCode());
    }
    @Test void customerCannotCancelAnotherCustomersRequest() throws Exception {
        String id=f.submit("1"); String email=f.email();
        var other=f.accounts.register(email,HttpTestServer.TEST_PASSWORD,"Synthetic",Role.TRADER,"Synthetic","Synthetic");
        f.accounts.changeStatus(f.server.adminId,other.getId(),AccountStatus.ACTIVE,"Synthetic",f.key());
        assertEquals(403,f.client(email).mutate("POST","/storage-requests/"+id+"/cancel",Map.of("reason","Synthetic")).statusCode());
    }
    @Test void receiptAndCostPrecisionErrorsHaveSafeResponses() throws Exception {
        String id=f.approved("1");
        var body=f.inspectionBody("1",true); body.put("temperatureCelsius","8.001");
        assertEquals(400,staff.mutate("POST","/storage-requests/"+id+"/inspections",body).statusCode());
        var deposit=f.depositBody(id,"1"); deposit.put("initialCostBdt","1.001");
        assertEquals(400,staff.mutate("POST","/deposits",deposit).statusCode());
    }
    @Test void acceptedHistorySurvivesInspectorRevocation() throws Exception {
        String id=f.approved("1");
        f.catalog.assignUser(f.server.adminId,f.warehouseId,f.staffId,false,f.key());
        try { assertEquals(201,manager.mutate("POST","/deposits",f.depositBody(id,"1")).statusCode()); }
        finally { f.catalog.assignUser(f.server.adminId,f.warehouseId,f.staffId,true,f.key()); }
    }
    @Test void groupedTotalsKeepDifferentCustomersSeparate() throws Exception {
        String email=f.email(); var other=f.accounts.register(email,HttpTestServer.TEST_PASSWORD,"Synthetic owner",Role.FARMER,"Synthetic","Synthetic");
        f.accounts.changeStatus(f.server.adminId,other.getId(),AccountStatus.ACTIVE,"Synthetic",f.key()); var client=f.client(email);
        for (String quantity:List.of("5.125","7.250")) {
            String id=responseId(client.mutate("POST","/storage-requests",f.requestBody(quantity)),201);
            f.intake.inspect(f.staffId,id,new BigDecimal(quantity),ProductCondition.GOOD,true,new BigDecimal("8"),"Synthetic",f.key());
            f.intake.decision(f.managerId,id,true,"Synthetic",f.key()); f.deposit(id,quantity);
        }
        f.deposit(f.approved("1.000"),"1.000");
        for (String group:List.of("total","product","warehouse","unit","customer")) {
            var totals=f.server.json.readTree(client.get("/inventory/summary?group="+group).body());
            assertEquals(1,totals.size()); assertEquals("12.375",totals.get(0).get("quantityKg").asText());
            assertEquals(2,totals.get(0).get("batchCount").asLong());
        }
        assertEquals(0,f.server.json.readTree(client.get("/batches?ownerId="+f.ownerId).body()).get("total").asLong());
    }
    @Test void inactiveOwnerCannotBeDepositedEvenAfterApproval() throws Exception {
        String id=f.approved("1"); f.accounts.changeStatus(f.server.adminId,f.ownerId,AccountStatus.SUSPENDED,"Synthetic",f.key());
        try { assertEquals(409,staff.mutate("POST","/deposits",f.depositBody(id,"1")).statusCode()); }
        finally { f.accounts.changeStatus(f.server.adminId,f.ownerId,AccountStatus.ACTIVE,"Synthetic",f.key()); owner=f.client(f.ownerEmail); }
    }
}
