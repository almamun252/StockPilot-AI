package com.almamun252.stockpilotai;

import static org.junit.Assert.*;
import java.time.Clock;
import java.util.*;
import bd.edu.diu.stockpilot.service.ProductConversation;
import bd.edu.diu.stockpilot.service.ConversationPrompt;
import static bd.edu.diu.stockpilot.service.ProductConversation.data;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class V12ProductChatTest {
    @Test public void upgradesAndKeepsOfflineConversationPrivate() throws Exception {
        var context=RuntimeEnvironment.getApplication();
        context.deleteDatabase("stockpilot-android.sqlite3");
        var previous=new LocalApi(context,4);
        login(previous,"farmer");
        var location=post(previous,"/v3/locations",Json.obj("name","V12 test store","storageType","HOME","environment","NORMAL_ROOM","active",true,"ventilation","UNKNOWN"));
        JSONObject crop=null;
        for (var product:previous.store.all("products"))
            if ("Soybean".equalsIgnoreCase(product.optString("name"))) crop=product;
        assertNotNull(crop);
        var stock=post(previous,"/v3/stocks",Json.obj("productId",crop.getString("id"),"locationId",location.getString("id"),"quantityKg","8","storedOn",LocalStore.today().toString(),"origin","OTHER","condition","UNKNOWN"));
        String stockId=stock.getString("id");
        previous.store.close();

        var api=new LocalApi(context,5);
        try {
            login(api,"farmer");
            assertEquals(5,api.store.getReadableDatabase().getVersion());
            var chat=post(api,"/v12/chats",Json.obj("stockType","OWNED","stockId",stockId));
            String path="/v12/chats/"+chat.getString("id");
            JSONObject question=Json.obj("messageId",UUID.randomUUID().toString(),"question","How should I care for this product?","intent","CARE","language","en");
            var answer=post(api,path+"/messages",question);
            assertEquals("LOCAL",answer.getJSONArray("turns").getJSONObject(0).getString("status"));
            assertEquals("8.000",answer.getJSONObject("context").getString("quantityKg"));
            var facts=answer.getJSONObject("context");
            assertFalse(facts.getBoolean("completeCosts"));
            assertTrue(facts.getJSONObject("financial").isNull("acquisitionBdt"));
            assertTrue(facts.getJSONObject("financial").isNull("estimatedProfitBdt"));
            assertEquals(1,post(api,path+"/messages",question).getJSONArray("turns").length());
            JSONObject other=Json.obj("messageId",UUID.randomUUID().toString(),"question","How should I store potatoes?","language","en");
            assertEquals("OTHER_PRODUCT",post(api,path+"/messages",other).getJSONArray("turns").getJSONObject(1).getString("status"));
            assertNaturalSoybeanFollowUp(api,stockId);
            login(api,"trader");
            assertThrows(bd.edu.diu.stockpilot.service.InputProblem.class,()->api.request("GET",path,null,null,-1));
            login(api,"farmer");
            api.request("DELETE",path,null,null,-1);
            assertThrows(bd.edu.diu.stockpilot.service.InputProblem.class,()->api.request("GET",path,null,null,-1));
        } finally {
            api.store.close();
        }
    }

    private static void assertNaturalSoybeanFollowUp(LocalApi api,String stockId) {
        var local=new NativeProductChat(api);
        String owner;
        try { owner=new Access(api.store,api.auth.current()).id; }
        catch (Exception failure) { throw new AssertionError(failure); }
        var service=new ProductConversation(local,local::context,(actor,language,input)->{
            try {
                var wire=new JSONObject(ConversationPrompt.payload(input,language,1024,facts->new JSONObject(facts).toString()));
                var messages=wire.getJSONArray("contents");
                var facts=new JSONObject(messages.getJSONObject(messages.length()-1).getJSONArray("parts").getJSONObject(0).getString("text"));
                assertEquals("Soybean",facts.getString("selectedProduct"));
                assertFalse(facts.getJSONObject("facts").getBoolean("completeCosts"));
                assertFalse(facts.getJSONObject("facts").has("financial"));
                if(messages.length()==1)
                    return data("scope","PRODUCT","topic","CARE","answer","রং বদলানোর পেছনে আর্দ্রতা থাকতে পারে।",
                        "cards",List.of("VALUE","MARKET","STORAGE"));
                assertEquals(3,messages.length());
                assertEquals("user",messages.getJSONObject(0).getString("role"));
                assertEquals("model",messages.getJSONObject(1).getString("role"));
                assertEquals("এখন কী করব?",facts.getString("question"));
                return data("scope","PRODUCT","topic","CARE","answer","রং বদলানো অংশটি আলাদা রাখুন।");
            } catch (JSONException failure) { throw new AssertionError(failure); }
        },Clock.systemUTC(),700,9000,6,1300);
        var conversation=service.create(owner,data("stockType","OWNED","stockId",stockId,"temporary",true));
        String id=conversation.get("id").toString();
        var first=service.send(owner,id,data("messageId",UUID.randomUUID().toString(),
            "question","আমার ফসলের রং পরিবর্তন হয়েছে","language","bn"));
        Map<String,Object> turn=ProductConversation.map(((List<?>)first.get("turns")).get(0));
        assertEquals("ANSWERED",turn.get("status"));
        assertEquals(Map.of(),turn.get("cards"));
        var second=service.send(owner,id,data("messageId",UUID.randomUUID().toString(),"question","এখন কী করব?","language","bn"));
        assertEquals("ANSWERED",ProductConversation.map(((List<?>)second.get("turns")).get(1)).get("status"));
    }

    private static void login(LocalApi api,String role) throws Exception {
        post(api,"/auth/login",Json.obj("email",role+"@stockpilot.demo","password","Demo@123"));
    }

    private static JSONObject post(LocalApi api,String path,JSONObject body) throws Exception {
        return (JSONObject)api.request("POST",path,body,UUID.randomUUID().toString(),-1);
    }
}
