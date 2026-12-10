package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.CatalogService;
import bd.edu.diu.stockpilot.application.inventory.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic fixture opts into V004; the174 untouched regression methods keep their V003 fixtures. */
final class IntakeFixture implements AutoCloseable {
    final HttpTestServer server;
    final AccountService accounts;
    final CatalogService catalog;
    final IntakeService intake;
    final JdbcTemplate jdbc;
    final String ownerId,ownerEmail,managerId,managerEmail,staffId,staffEmail,productId,warehouseId,unitId,rateId;
    IntakeFixture() throws Exception {
        server=new HttpTestServer("stockpilot.database.target-version=4");
        accounts=server.context.getBean(AccountService.class); catalog=server.context.getBean(CatalogService.class);
        intake=server.context.getBean(IntakeService.class); jdbc=server.context.getBean(JdbcTemplate.class);
        managerEmail=email(); staffEmail=email(); ownerEmail=email();
        managerId=accounts.createPrivileged(server.adminId,managerEmail,HttpTestServer.TEST_PASSWORD,"Synthetic manager",Role.WAREHOUSE_MANAGER).getId();
        staffId=accounts.createPrivileged(server.adminId,staffEmail,HttpTestServer.TEST_PASSWORD,"Synthetic staff",Role.WAREHOUSE_STAFF).getId();
        ownerId=accounts.register(ownerEmail,HttpTestServer.TEST_PASSWORD,"Synthetic farmer",Role.FARMER,"Synthetic","Synthetic").getId();
        accounts.changeStatus(server.adminId,ownerId,AccountStatus.ACTIVE,"Synthetic activation",key());
        String category=catalog.saveCategory(server.adminId,null,"Synthetic "+key(),"Unverified fixture",true,key()).getDomain().getId();
        productId=catalog.saveProduct(server.adminId,null,"Synthetic crop",category,"Unverified settings","KG",30,BigDecimal.ZERO,
                new BigDecimal("30"),false,Set.of(StorageType.GENERAL),true,key()).getDomain().getId();
        warehouseId=catalog.saveWarehouse(server.adminId,null,managerId,"Synthetic warehouse","Synthetic","Synthetic",true,key()).getDomain().getId();
        catalog.assignUser(server.adminId,warehouseId,staffId,true,key());
        unitId=catalog.saveUnit(server.adminId,null,"SYN-"+key(),StorageType.GENERAL,new BigDecimal("1000.000"),warehouseId,
                new BigDecimal("5"),new BigDecimal("10"),false,true,key()).getDomain().getId();
        rateId=key();
        // Previously configured historical rate, not a production backdating endpoint.
        server.context.getBean(CatalogRepository.class).addRate(new StorageRate(rateId,unitId,Instant.parse("2026-12-01T00:00:00Z"),
                BillingPeriod.DAILY,new BigDecimal("0.123456"),new BigDecimal("0.020000"),BigDecimal.ZERO));
    }
    String key() { return UUID.randomUUID().toString(); }
    String email() { return key()+"@example.invalid"; }
    HttpTestServer.Client client(String email) throws Exception {
        var client=server.client(); assertEquals(200,client.login(email,HttpTestServer.TEST_PASSWORD).statusCode()); return client;
    }
    Map<String,Object> requestBody(String quantity) {
        return new HashMap<>(Map.of("productId",productId,"warehouseId",warehouseId,"quantityKg",quantity,
                "harvestOn","2026-12-01","ownProduce",true,"notes","Synthetic request"));
    }
    Map<String,Object> inspectionBody(String quantity,boolean accepted) {
        return new HashMap<>(Map.of("receivedKg",quantity,"condition","GOOD","accepted",accepted,"temperatureCelsius","8.00","notes","Synthetic physical measurement"));
    }
    Map<String,Object> depositBody(String request,String quantity) {
        return new HashMap<>(Map.of("requestId",request,"unitId",unitId,"acceptedKg",quantity,"initialCostBdt","100.01","expiresOn","2027-01-01"));
    }
    String submit(String quantity) {
        return intake.submit(ownerId,productId,warehouseId,new BigDecimal(quantity),LocalDate.of(2026,12,1),true,null,null,null,null,"Synthetic",key()).getId();
    }
    String approved(String quantity) {
        String id=submit(quantity);
        intake.inspect(staffId,id,new BigDecimal(quantity),ProductCondition.GOOD,true,new BigDecimal("8"),"Synthetic intake",key());
        intake.decision(managerId,id,true,"Synthetic approval",key()); return id;
    }
    InventoryData.Batch deposit(String request,String quantity) {
        return intake.completeDeposit(staffId,request,unitId,new BigDecimal(quantity),new BigDecimal("100.01"),LocalDate.of(2027,1,1),key());
    }
    @Override public void close() { server.close(); }
}
