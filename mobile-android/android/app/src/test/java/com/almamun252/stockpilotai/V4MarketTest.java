package com.almamun252.stockpilotai;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35,manifest=Config.NONE)
public class V4MarketTest {
 @Test public void priceListUsesRecordedDatesAndProvenanceWithoutMutatingDatabase()throws Exception{
  var context=RuntimeEnvironment.getApplication();context.deleteDatabase("stockpilot-android.sqlite3");var api=new LocalApi(context, 2);api.request("POST","/auth/login",Json.obj("email","farmer@stockpilot.demo","password","Demo@123"),UUID.randomUUID().toString(),-1);
  var observation=api.store.all("observations").get(0);String market=observation.getString("market_id"),type=observation.getString("price_type");JSONObject response=(JSONObject)api.request("GET","/v4/market-prices?marketId="+market+"&priceType="+type+"&provenance=SIMULATED",null,"",-1);assertTrue(response.getJSONArray("items").length()>0);for(int i=0;i<response.getJSONArray("items").length();i++){var row=response.getJSONArray("items").getJSONObject(i);assertEquals("SIMULATED",row.getString("provenance"));assertTrue(row.getString("observedOn").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"));assertFalse(row.getString("productName").isBlank());}try(var cursor=api.store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM receipts",null)){cursor.moveToFirst();assertEquals(0,cursor.getInt(0));}api.store.close();
 }
}
