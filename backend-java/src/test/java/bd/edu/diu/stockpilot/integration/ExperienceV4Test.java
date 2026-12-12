package bd.edu.diu.stockpilot.integration;
import bd.edu.diu.stockpilot.application.experience.ExperienceService;
import bd.edu.diu.stockpilot.application.owned.OwnedInventoryService;
import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.infrastructure.persistence.SchemaMigrationRunner;
import bd.edu.diu.stockpilot.service.SaleReviewService;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static bd.edu.diu.stockpilot.application.owned.OwnedValues.*;
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
final class ExperienceV4Test {
 private Phase12Fixture fixture;private OwnedInventoryService inventory;private ExperienceService experience;
 @BeforeAll void setup()throws Exception{fixture=new Phase12Fixture();new SchemaMigrationRunner(fixture.jdbc.getDataSource(),true,10).migrate();inventory=fixture.server.context.getBean(OwnedInventoryService.class);experience=fixture.server.context.getBean(ExperienceService.class);}
 @AfterAll void close(){if(fixture!=null)fixture.close();}
 private String stock(boolean complete){String place=inventory.saveLocation(fixture.owner,null,fields("name","V4 isolated location","storageType","HOME","environment","UNKNOWN","ventilation","UNKNOWN","active",true),fixture.key()).get("id").toString();return inventory.register(fixture.owner,fields("productId",fixture.product,"locationId",place,"origin","OTHER","storedOn",fixture.today.toString(),"quantityKg","3","acquisitionBdt",complete?"100.01":null,"transportBdt",complete?"0":null,"handlingBdt",complete?"0":null,"costsComplete",complete,"condition","NORMAL"),fixture.key()).get("id").toString();}
 private Map<String,Object> input(String stock,String quantity){return fields("context","OWNED","id",stock,"quantityKg",quantity,"priceBdtPerKg","100","transportBdt","0","handlingBdt","0","otherBdt","0");}
 @Test void unknownRegistrationAndReadOnlyReviewPreserveAuthorization(){String stock=stock(false);var result=experience.review(fixture.owner,input(stock,"1"));assertNull(result.get("profitBdt"));assertEquals("3.000",inventory.detail(fixture.owner,stock).get("quantityKg"));assertThrows(AccountException.class,()->experience.review(fixture.manager,input(stock,"1")));assertThrows(IllegalArgumentException.class,()->experience.review(fixture.owner,input(stock,"4")));assertEquals(10,fixture.jdbc.queryForObject("SELECT MAX(version) FROM schema_migrations",Integer.class));}
 @Test void partialAndFullSaleReviewMatchPersistedProfitAndLedger(){String stock=stock(true);var first=experience.review(fixture.owner,input(stock,"1"));assertEquals("33.34",first.get("allocatedCostBdt"));var sale=fields("quantityKg","1","priceBdtPerKg","100","transportBdt","0","handlingBdt","0","otherBdt","0","soldOn",fixture.today.toString());String key=fixture.key();inventory.sell(fixture.owner,stock,sale,key);inventory.sell(fixture.owner,stock,sale,key);var rest=experience.review(fixture.owner,input(stock,"2"));assertEquals("66.67",rest.get("allocatedCostBdt"));sale.put("quantityKg","2");var result=inventory.sell(fixture.owner,stock,sale,fixture.key());assertEquals("0.000",result.get("quantityKg"));assertEquals("199.99",result.get("realizedProfitBdt"));var view=experience.accounts(fixture.owner,null,null);assertTrue(((List<?>)view.get("transactions")).size()>=3);assertNotNull(view.get("storedQuantityKg"));}
 @Test void preciseCostPreviewUsesJavaAndRoundedHalfQuantity(){var result=new SaleReviewService().cost(new BigDecimal("3.001"),new BigDecimal("12.345678"));assertEquals("37.05",result.get("totalBdt"));assertEquals("1.500",result.get("halfKg"));}
}
