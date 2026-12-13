package com.almamun252.stockpilotai;

import static org.junit.Assert.*;
import bd.edu.diu.stockpilot.service.InputProblem;
import java.util.UUID;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class V11RegistrationTest {
  @Test
  public void completeCostsRequireExplicitAmountsAndPartialCostsAreRetained() throws Exception {
    var context=RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var api=new LocalApi(context,4);
    try {
      post(api,"/auth/login",Json.obj("email","farmer@stockpilot.demo","password","Demo@123"));
      String product=api.store.all("products").get(0).getString("id");
      JSONObject location=post(api,"/v3/locations",Json.obj("name","V11 fixture","storageType","HOME","environment","NORMAL_ROOM","ventilation","UNKNOWN","active",true));
      JSONObject body=Json.obj("productId",product,"locationId",location.getString("id"),"quantityKg","10","storedOn",LocalStore.today().toString(),
          "origin","OTHER","condition","NORMAL","acquisitionBdt","100","handlingBdt","5","costsComplete",true);
      InputProblem missing=assertThrows(InputProblem.class,()->post(api,"/v3/stocks",body));
      assertEquals("INCOMPLETE_COSTS",missing.code());
      assertEquals("EXPLICIT_COST_REQUIRED",missing.fields().get("transportBdt"));
      var complete=post(api,"/v3/stocks",body.put("transportBdt","0"));
      assertEquals("105.00",complete.getString("remainingInvestmentBdt"));
      assertEquals(1,complete.getInt("costs_complete"));
      assertEquals(2,complete.getJSONArray("expenses").length());
      body.put("costsComplete",false).put("acquisitionBdt",JSONObject.NULL).put("transportBdt","25").put("handlingBdt",JSONObject.NULL);
      var partial=post(api,"/v3/stocks",body);
      assertTrue(partial.isNull("acquisition_paisa"));
      assertEquals("25.00",partial.getString("remainingInvestmentBdt"));
      assertEquals(0,partial.getInt("costs_complete"));
      assertEquals(1,partial.getJSONArray("expenses").length());
      var preview=post(api,"/v4/registration-cost-preview",Json.obj("quantityKg","10","priceBdtPerKg","12.35","handlingBdt","0.50"));
      assertEquals("124.00",preview.getString("totalKnownBdt"));
    } finally {
      api.store.close();
    }
  }

  private JSONObject post(LocalApi api,String path,JSONObject body) throws Exception {
    return (JSONObject)api.request("POST",path,body,UUID.randomUUID().toString(),-1);
  }
}

