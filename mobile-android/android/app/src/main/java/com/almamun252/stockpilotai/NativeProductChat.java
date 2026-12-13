package com.almamun252.stockpilotai;

import android.database.sqlite.SQLiteDatabase;
import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import bd.edu.diu.stockpilot.service.ProductConversation;
import bd.edu.diu.stockpilot.service.ProductConversation.Focus;
import bd.edu.diu.stockpilot.service.InputProblem;
import java.time.*;
import java.util.*;
import org.json.*;
import static bd.edu.diu.stockpilot.service.ProductConversation.data;
import static bd.edu.diu.stockpilot.service.ProductConversation.str;

/** Bridges private Android SQLite and the existing native provider to the shared conversation rules. */
final class NativeProductChat implements ProductConversation.Store {
    private final LocalApi api;
    private final ProductConversation chats;
    NativeProductChat(LocalApi api) {
        this.api=api;
        chats=new ProductConversation(this,this::context,this::reply,Clock.systemUTC(),
            BuildConfig.CHAT_MESSAGE_LENGTH,BuildConfig.CHAT_CONTEXT_LENGTH,BuildConfig.CHAT_RECENT_LIMIT,BuildConfig.CHAT_RESPONSE_LENGTH);
    }

    static void initialize(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE product_conversations(id TEXT PRIMARY KEY,owner_id TEXT NOT NULL REFERENCES users(id),stock_type TEXT NOT NULL,stock_id TEXT NOT NULL,version INTEGER NOT NULL,updated_at TEXT NOT NULL,data TEXT NOT NULL)");
        db.execSQL("CREATE INDEX product_conversations_owner_stock ON product_conversations(owner_id,stock_type,stock_id,updated_at)");
    }

    Object request(Access actor,String method,String route,JSONObject query,JSONObject body) throws Exception {
        if (!Set.of("FARMER","TRADER","WAREHOUSE_MANAGER").contains(actor.role)) Access.deny();
        var fields=Json.map(body);
        String[] path=route.split("/");
        if(path.length==3) {
            if(method.equals("GET"))return new JSONArray(chats.list(actor.id,query.optString("stockType"),query.optString("stockId")));
            if(method.equals("POST"))return new JSONObject(chats.create(actor.id,fields));
        }
        if(path.length==4 && "context".equals(path[3]) && "GET".equals(method))return new JSONObject(chats.context(actor.id,query.optString("stockType"),query.optString("stockId"),query.optString("marketId")));
        if(path.length==5 && "messages".equals(path[4]) && "POST".equals(method))return new JSONObject(chats.send(actor.id,path[3],fields));
        if(path.length==4) {
            if(method.equals("GET"))return new JSONObject(chats.read(actor.id,path[3]));
            if(method.equals("PATCH"))return new JSONObject(chats.update(actor.id,path[3],fields));
            if(method.equals("DELETE")) {chats.delete(actor.id,path[3]);return Json.obj("deleted",true);}
        }
        throw new NativeFailure(404,"Conversation operation unavailable");
    }

    @Override public Map<String,Object> load(String owner,String id) {
        try(var cursor=api.store.getReadableDatabase().rawQuery("SELECT data FROM product_conversations WHERE owner_id=? AND id=?",new String[]{owner,id})) {
            return cursor.moveToFirst()?decode(cursor.getString(0)):null;
        }
    }

    @Override public List<Map<String,Object>> list(String owner,String type,String stock) {
        List<Map<String,Object>> result=new ArrayList<>();
        try(var cursor=api.store.getReadableDatabase().rawQuery("""
            SELECT json_remove(data,'$.turns','$.context','$.changeKey','$.contextMarkers') FROM product_conversations
            WHERE owner_id=? AND stock_type=? AND stock_id=?
            ORDER BY json_extract(data,'$.pinned') DESC,updated_at DESC,id LIMIT 100
            """,new String[]{owner,type,stock})) {
            while(cursor.moveToNext())result.add(decode(cursor.getString(0)));
        }
        return result;
    }

    @Override public boolean save(String owner,Map<String,Object> row,int expected) {
        String json=new JSONObject(row).toString();
        var db=api.store.getWritableDatabase();
        if(expected<0) {
            try(var statement=db.compileStatement("INSERT OR IGNORE INTO product_conversations VALUES(?,?,?,?,?,?,?)")) {
                int index=0;
                for(Object item:List.of(row.get("id"),owner,row.get("stockType"),row.get("stockId"),row.get("version"),row.get("updatedAt"),json))
                    statement.bindString(++index,str(item));
                return statement.executeInsert()!=-1;
            }
        }
        var values=new android.content.ContentValues();
        values.put("data",json);
        values.put("version",((Number)row.get("version")).intValue());
        values.put("updated_at",str(row.get("updatedAt")));
        return db.update("product_conversations",values,"owner_id=? AND id=? AND version=?",new String[]{owner,str(row.get("id")),String.valueOf(expected)})==1;
    }

    @Override public void delete(String owner,String id) {
        api.store.getWritableDatabase().delete("product_conversations","owner_id=? AND id=?",new String[]{owner,id});
    }

    private Map<String,Object> decode(String value) {
        try {return Json.map(new JSONObject(value));}
        catch(Exception error){throw new IllegalStateException("Invalid saved conversation",error);}
    }

    private Map<String,Object> reply(String owner,String language,Map<String,Object> input) {
        try {
            var actor=current(owner);
            return Json.map(api.care.conversation(actor,input,language));
        } catch(ProviderFailure failure) {
            throw failure;
        } catch(NativeFailure failure) {
            throw new ProviderFailure(failure.status==429?"RATE_LIMITED":failure.status==409||failure.status==401||failure.status==403
                ?"MISSING_OR_INVALID_KEY":"PROVIDER_UNAVAILABLE");
        } catch(JSONException error) {
            throw new ProviderFailure("INVALID_RESPONSE");
        } catch(Exception error) {
            throw new ProviderFailure("PROVIDER_UNAVAILABLE");
        }
    }

    private Access current(String owner) throws Exception {
        var actor=new Access(api.store,api.auth.current());
        if(!actor.id.equals(owner)) Access.deny();
        return actor;
    }

    ProductConversation.Context context(String owner,String type,String id,String market,Focus focus) {
        try {
            return loadContext(current(owner),type,id,market,focus);
        } catch (NativeFailure failure) {
            throw failure;
        } catch (Exception error) {
            if (BuildConfig.DEBUG) android.util.Log.w("StockPilot","Product chat context: "+error.getClass().getSimpleName());
            throw new InputProblem("CHAT_CONTEXT_FAILED",Map.of());
        }
    }

    private ProductConversation.Context loadContext(Access actor,String type,String id,String market,Focus focus) throws Exception {
        boolean own="OWNED".equals(type);
        if(!api.store.kind(id).equals(own?"owned":"batches")) Access.deny();
        var row=actor.own(id);
        String product=row.optString("productId",row.optString("product_id"));
        var crop=api.store.get(product);
        var category=api.store.get(crop.getString("categoryId"));
        var room=new LinkedHashMap<String,Object>();
        var condition=new LinkedHashMap<String,Object>();
        var changes=data("version",row.optInt("version"),"quantity",Json.kg(row).toPlainString());
        var facts=data("product",crop.getString("name"),"category",category.optString("name"),"quantityKg",Json.kg(row).toPlainString());
        if(own) {
            facts.putAll(pick(row,"variety","origin","origin_on","stored_on","packaging"));
            facts.put("initialQuantityKg",java.math.BigDecimal.valueOf(row.optLong("original_grams"),3));
            facts.put("completeCosts",row.optInt("costs_complete")==1 || row.optBoolean("costs_complete"));
            if(!row.isNull("location_id")) room.putAll(pick(actor.own(row.getString("location_id")),"name","storage_type","environment","ventilation"));
            else if(!row.isNull("unit_id")) {
                var unit=api.store.get(row.getString("unit_id"));
                room.putAll(data("name",unit.optString("code"),"storage_type",unit.optString("storageType")));
            }
            if(focus.needsFinances()) {
                facts.put("expenses",api.owned.history(id,"product-expenses").stream().limit(12)
                    .map(expense->pick(expense,"category","amountBdt","paid","spent_on")).toList());
                facts.put("sales",api.owned.history(id,"personal-sales").stream().limit(4)
                    .map(sale->pick(sale,"quantityKg","revenueBdt","profitBdt","sold_on")).toList());
            }
        } else {
            facts.put("stored_on",row.optString("depositedAt"));
            facts.put("initialQuantityKg",row.optString("originalKg"));
            var unit=api.store.get(row.getString("unitId"));
            var rate=api.store.get(row.getString("rateId"));
            var facility=api.store.get(row.getString("warehouseId"));
            room.putAll(data("name",facility.optString("name"),"storage_type",unit.optString("storageType"),"period",rate.optString("period")));
            var plan=api.bookings.plan(row.optString("requestId",row.optString("request_id")));
            room.putAll(pick(plan,"phase","collectionOn","packaging"));
            if(plan.optJSONObject("terms")!=null)room.putAll(pick(plan.getJSONObject("terms"),"durationDays"));
            if(plan.optJSONObject("extension")!=null)room.put("extension",pick(plan.getJSONObject("extension"),"status","additionalDays","collectionOn"));
            facts.put("completeCosts",plan.optBoolean("costsComplete",true));
            if(Json.kg(row).signum()>0) {
                Instant now=Instant.now();
                room.put("extra30DaysBdt",api.domain.charge(row,Json.kg(row),now,now.plus(Duration.ofDays(30))).toPlainString());
            }
        }
        var observations=own?new JSONArray(api.owned.history(id,"conditions")):api.history(actor,id,"quality");
        List<Map<String,Object>> measured=new ArrayList<>();
        for(int index=0;index<Math.min(3,observations.length());index++) measured.add(pick(observations.getJSONObject(index),
            "condition","observed_at","inspected_at","inspectedAt","temperatureCelsius","humidityPercent","remainingShelfDays","observedDamagedKg"));
        condition.put("condition",measured.isEmpty()?"UNKNOWN":measured.get(0).getOrDefault("condition","UNKNOWN"));
        condition.put("observations",measured);
        facts.put("condition",condition.get("condition"));
        facts.put("inspection",condition);
        facts.put("storage",room);
        var financial=focus.needsPrices()?new NativeProductOverview(api).read(actor,"/v10/product-overview/"+type+"/"+id,Json.obj("marketId",market)):new JSONObject();
        Map<String,Object> prices=pick(financial,"priceBdtPerKg","priceSource","priceObservedOn");
        if(focus.needsPrices()) changes.put("market",new LinkedHashMap<>(prices));
        if(!prices.isEmpty() && (focus==Focus.MARKET || focus==Focus.OVERVIEW)) {
            prices.put("priceType","WHOLESALE");
            prices.put("market",api.store.get(market).optString("name"));
            var series=api.store.marketSeries(product,market,"WHOLESALE",financial.getString("priceSource"),
                LocalStore.today().minusDays(30).toString(),LocalStore.today().toString());
            if(!series.isEmpty()) prices.putAll(pick(series.get(series.size()-1),"source","verified","verification"));
            if(series.size()>1) prices.put("earlierPriceBdtPerKg",java.math.BigDecimal.valueOf(series.get(0).getLong("price_micro_bdt"),6));
            List<Map<String,Object>> comparisons=new ArrayList<>();
            LocalDate observed=LocalDate.parse(financial.getString("priceObservedOn"));
            for(var location:api.store.all("markets")) {
                String other=location.getString("id");
                if(other.equals(market)||!location.optBoolean("active",true))continue;
                var reports=api.store.marketSeries(product,other,"WHOLESALE",financial.getString("priceSource"),observed.minusDays(7).toString(),observed.toString());
                if(reports.isEmpty())continue;
                var latest=reports.get(reports.size()-1);
                var price=java.math.BigDecimal.valueOf(latest.getLong("price_micro_bdt"),6);
                comparisons.add(data("market",location.optString("name"),"priceBdtPerKg",price,"observedOn",latest.getString("observed_on"),
                  "grossBdt",bd.edu.diu.stockpilot.service.StockValuation.estimate(Json.kg(row),price,null).get("estimatedValueBdt")));
                if(comparisons.size()==2)break;
            }
            prices.put("comparisons",comparisons);
            for(var forecast:api.store.all("forecasts")) {
                if(product.equals(forecast.optString("product_id")) && market.equals(forecast.optString("market_id"))
                  && financial.getString("priceSource").equals(forecast.optString("provenance"))
                  && forecast.optString("target_on").compareTo(LocalStore.today().toString())>=0) {
                    var estimate=pick(forecast,"target_on","algorithm","cutoff_on");
                    if (forecast.has("price_micro_bdt")) estimate.put("priceBdtPerKg",java.math.BigDecimal.valueOf(forecast.getLong("price_micro_bdt"),6));
                    prices.put("forecast",estimate);
                    break;
                }
            }
        }
        var money=Json.map(financial);
        if(!own && focus.needsFinances()) addWarehouseSales(id,Boolean.TRUE.equals(facts.get("completeCosts")),facts,money);
        facts.put("financial",money);
        facts.put("market",prices);
        if(focus!=Focus.INVENTORY) changes.put("condition",condition);
        changes.put("collection",room.get("collectionOn"));
        if(focus.needsFinances()) changes.put("costs",pick(new JSONObject(money),"acquisitionBdt","recordedOperatingCostBdt","realizedSalesBdt","realizedProfitBdt"));
        changes.put("costsComplete",facts.get("completeCosts"));
        var aliases=new LinkedHashMap<String,List<String>>();
        for(var item:api.store.all("products")) aliases.put(item.getString("id"),new ArrayList<>(List.of(item.optString("name"))));
        try(var cursor=api.store.getReadableDatabase().rawQuery("SELECT record_id,name_en,name_bn FROM catalog_localizations WHERE kind='product' AND active=1 LIMIT 1000",null)) {
            while(cursor.moveToNext()) {
                var names=aliases.get(cursor.getString(0));
                if(names!=null) for(int i=1;i<=2;i++) if(!cursor.isNull(i) && !cursor.getString(i).isBlank())names.add(cursor.getString(i));
            }
        }
        return new ProductConversation.Context(facts,data("VALUE",money,"MARKET",prices,"STORAGE",room,"CONDITION",condition),product,aliases,changes);
    }

    private void addWarehouseSales(String batch,boolean complete,Map<String,Object> facts,Map<String,Object> money) throws Exception {
        var recent=new ArrayList<Map<String,Object>>();
        java.math.BigDecimal revenue=java.math.BigDecimal.ZERO, profit=java.math.BigDecimal.ZERO;
        try(var cursor=api.store.getReadableDatabase().rawQuery("""
            SELECT sale.data FROM entities sale JOIN entities release ON release.id=sale.parent
            WHERE sale.kind='sales' AND release.kind='releases' AND
                  COALESCE(json_extract(release.data,'$.batchId'),json_extract(release.data,'$.batch_id'))=?
            ORDER BY json_extract(sale.data,'$.soldAt') DESC,sale.id
            """,new String[]{batch})) {
            boolean knownProfit=complete, hasSales=false;
            while(cursor.moveToNext()) {
                hasSales=true;
                var sale=new JSONObject(cursor.getString(0));
                revenue=revenue.add(java.math.BigDecimal.valueOf(sale.getLong("revenue_paisa"),2));
                if(sale.isNull("profit_paisa")) knownProfit=false;
                else profit=profit.add(java.math.BigDecimal.valueOf(sale.getLong("profit_paisa"),2));
                if(recent.size()<4) {
                    var snapshot=pick(sale,"quantityKg","revenueBdt","profitBdt","soldAt");
                    if(!complete) snapshot.remove("profitBdt");
                    recent.add(snapshot);
                }
            }
            if(hasSales) {
                money.put("realizedSalesBdt",revenue);
                if(knownProfit) money.put("realizedProfitBdt",profit);
            }
        }
        facts.put("sales",recent);
    }

    private static Map<String,Object> pick(JSONObject row,String... keys) {
        Map<String,Object> fields=new LinkedHashMap<>();
        for(String key:keys) if(!row.isNull(key))fields.put(key,row.opt(key));
        return fields;
    }
}
