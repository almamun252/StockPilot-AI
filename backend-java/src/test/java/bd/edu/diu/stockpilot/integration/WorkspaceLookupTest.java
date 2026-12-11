package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** Readable selectors retain the same ownership and current-assignment boundary as the workflows. */
class WorkspaceLookupTest {
    @Test void lookupNamesAreScopedAndDoNotGrantPrivateAdministratorAccess() throws Exception {
        try(var fixture=new Phase12Fixture()){
            var service=fixture.server.context.getBean(WorkspaceLookupService.class);
            assertEquals(1,service.find(fixture.owner,"batch",fixture.batch,0,100).size());
            assertTrue(service.find(fixture.owner,"batch",fixture.batch,0,100).get(0).get("label").toString().contains("Synthetic crop"));
            String stranger=fixture.accounts.register(fixture.email(),HttpTestServer.TEST_PASSWORD,"Unrelated customer",Role.FARMER,"Synthetic","Synthetic").getId();
            fixture.accounts.changeStatus(fixture.server.adminId,stranger,AccountStatus.ACTIVE,"Test activation",fixture.key());
            assertTrue(service.find(stranger,"batch",fixture.batch,0,100).isEmpty());
            assertTrue(service.find(fixture.server.adminId,"batch",fixture.batch,0,100).isEmpty());
            assertTrue(service.find(fixture.owner,"person",stranger,0,100).isEmpty());
            assertTrue(service.find(fixture.manager,"person",stranger,0,100).isEmpty());
            assertEquals(1,service.find(fixture.manager,"person",fixture.owner,0,100).size());
            assertEquals(1,service.find(fixture.staff,"batch",fixture.batch,0,100).size());
            fixture.catalog.assignUser(fixture.server.adminId,fixture.warehouse,fixture.staff,false,fixture.key());
            assertTrue(service.find(fixture.staff,"batch",fixture.batch,0,100).isEmpty());
            assertTrue(service.find(fixture.staff,"invoice","",0,100).isEmpty());
            assertThrows(IllegalArgumentException.class,()->service.find(fixture.owner,"product","x".repeat(121),0,100));
        }
    }
    @Test void endpointRequiresAuthenticationAndReturnsOnlySafeLabels() throws Exception {
        try(var fixture=new Phase12Fixture()){
            var client=fixture.server.client();assertEquals(401,client.get("/workspace/lookup?kind=product").statusCode());
            client.login(fixture.accounts.ownProfile(fixture.owner).getEmail(),HttpTestServer.TEST_PASSWORD);
            var response=client.get("/workspace/lookup?kind=product");assertEquals(200,response.statusCode());
            var list=fixture.server.json.readTree(response.body());assertTrue(list.size()>0);assertEquals(2,list.get(0).size());assertTrue(list.get(0).has("label"));
            assertEquals(400,client.get("/workspace/lookup?kind=invalid").statusCode());
        }
    }
}
