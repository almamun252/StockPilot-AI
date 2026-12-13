package com.almamun252.stockpilotai;

import static org.junit.Assert.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class V7PresentationTest {
  @Test public void offlineCatalogHasStableImageIdentityWithoutBusinessChanges() throws Exception {
    var context=RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var api=new LocalApi(context);
    api.request("POST","/auth/login",Json.obj("email","farmer@stockpilot.demo","password","Demo@123"),"",-1);
    var response=(JSONObject)api.request("GET","/v5/catalog/products?size=100",null,"",-1);
    JSONArray products=response.getJSONArray("items");assertEquals(30,products.length());
    java.util.Set<String> keys=new java.util.HashSet<>();
    for(int i=0;i<products.length();i++)keys.add(products.getJSONObject(i).getString("catalogKey"));
    assertEquals(30,keys.size());assertTrue(keys.contains("Mukhi Taro"));assertTrue(keys.contains("Paddy"));
    assertTrue(api.store.all("owned").isEmpty());assertTrue(api.store.all("sales").isEmpty());
    assertEquals(3,api.store.getReadableDatabase().getVersion());api.store.close();
  }
}
