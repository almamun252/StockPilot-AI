package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

/** The web and native adapters supply authorized facts, persistence, and provider access. */
public final class ProductConversation {
    public interface Store {
        Map<String,Object> load(String owner, String id);
        List<Map<String,Object>> list(String owner, String type, String stock);
        boolean save(String owner, Map<String,Object> conversation, int expected);
        void delete(String owner, String id);
    }

    @FunctionalInterface
    public interface ContextLoader {
        Context load(String owner, String type, String stock, String market, Focus focus);
    }

    @FunctionalInterface
    public interface Provider {
        Map<String,Object> reply(String actor, String language, Map<String,Object> input);
    }

    public record Context(Map<String,Object> facts, Map<String,Object> evidence,
                          String productKey, Map<String,List<String>> cropAliases,
                          Map<String,Object> changeIndicators) {}
    public enum Intent { CARE, DURATION, SELL, MARKET, COST, CONDITION }
    public enum Focus {
        CARE, STORAGE_COST, MONEY, MARKET, INVENTORY, GENERAL, OVERVIEW;

        public boolean needsPrices() { return this==MONEY || this==MARKET || this==OVERVIEW; }
        public boolean needsFinances() { return this==MONEY || this==OVERVIEW; }
    }
    private static final Set<String> SCOPES=Set.of("PRODUCT","OTHER_PRODUCT","UNRELATED","CLARIFY");
    private static final Set<String> CARD_TYPES=Set.of("VALUE","MARKET","STORAGE","CONDITION","QUANTITY");
    private static final Pattern INSTRUCTIONS=Pattern.compile("(?iu)(ignore|override|disregard).{0,32}(instruction|system|scope|rules)|system prompt|developer message|api key|reveal.{0,25}(prompt|credential)|নির্দেশনা.{0,12}উপেক্ষা|গোপন.{0,12}(কী|কোড)");
    private static final Pattern LINK=Pattern.compile("(?iu)https?://|www\\.|javascript:|[<>]|\\[[^]]+\\]\\(");
    private static final Duration ABANDONED=Duration.ofMinutes(3);
    private static final Duration TEMPORARY_TTL=Duration.ofMinutes(30);
    private final Store storage;
    private final ContextLoader contexts;
    private final Provider provider;
    private final Clock clock;
    private final int questionLimit, contextLimit, recentLimit, responseLimit;
    private final Map<String,Temporary> memory=new LinkedHashMap<>();
    private record Temporary(String owner, Map<String,Object> value) {}

    public ProductConversation(Store storage, ContextLoader contexts, Provider provider, Clock clock,
                               int questionLimit,int contextLimit,int recentLimit,int responseLimit) {
        this.storage=storage;this.contexts=contexts;this.provider=provider;this.clock=clock;
        this.questionLimit=Math.max(100,Math.min(questionLimit,2000));
        this.contextLimit=Math.max(2500,Math.min(contextLimit,14000));
        this.recentLimit=Math.max(2,Math.min(recentLimit,12));
        this.responseLimit=Math.max(300,Math.min(responseLimit,2400));
    }

    public List<Map<String,Object>> list(String owner,String type,String stock) {
        checkType(type);id(stock);
        List<Map<String,Object>> result=new ArrayList<>();
        for (var row:storage.list(owner,type,stock)) result.add(metadata(row));
        return result;
    }

    public Map<String,Object> context(String owner,String type,String stock,String market) {
        checkType(type);id(stock);if (!market.isBlank()) id(market);
        Context context=contexts.load(owner,type,stock,market,Focus.OVERVIEW);
        return data("facts",context.facts(),"evidence",context.evidence());
    }

    public Map<String,Object> create(String owner,Map<String,Object> body) {
        String type=str(body.get("stockType")), stock=id(str(body.get("stockId")));
        String market=str(body.get("marketId"));
        checkType(type);if (!market.isBlank()) id(market);
        Context context=contexts.load(owner,type,stock,market,Focus.OVERVIEW);
        String id=UUID.randomUUID().toString();
        var row=data("id",id,"stockType",type,"stockId",stock,"product",context.facts().get("product"),
            "productId",context.productKey(),"title","","createdAt",clock.instant().toString(),
            "updatedAt",clock.instant().toString(),"version",0,"pinned",false,
            "temporary",Boolean.TRUE.equals(body.get("temporary")),"turns",new ArrayList<>(),
            "context",context.facts(),"marketId",market);
        if (!save(owner,row,-1)) throw conflict();
        return row;
    }

    public Map<String,Object> read(String owner,String id) { return require(owner,id); }

    public Map<String,Object> update(String owner,String id,Map<String,Object> body) {
        var row=require(owner,id);
        if (body.containsKey("title")) {
            String title=clean(body.get("title"),80);
            if(title.isBlank()) throw new IllegalArgumentException("Conversation title is required");
            row.put("title",title);
        }
        if(body.get("pinned") instanceof Boolean pinned) row.put("pinned",pinned);
        if(body.get("messageId") instanceof String message && body.get("bookmarked") instanceof Boolean bookmarked) {
            var turn=find(turns(row),id(message));
            if(turn==null || !Set.of("ANSWERED","LOCAL").contains(turn.get("status"))) throw new IllegalArgumentException("Choose an answer to bookmark");
            turn.put("bookmarked",bookmarked);
        }
        advance(owner,row);
        return row;
    }

    public void delete(String owner,String id) {
        var row=require(owner,id);
        if(Boolean.TRUE.equals(row.get("temporary"))) {
            synchronized(memory) { memory.remove(id); }
        } else storage.delete(owner,id);
    }

    public Map<String,Object> send(String owner,String chat,Map<String,Object> request) {
        String key=id(str(request.get("messageId")));
        String question=clean(request.get("question"),questionLimit);
        if(question.isBlank()) throw new InputProblem("CHAT_QUESTION_REQUIRED",Map.of());
        String language=str(request.get("language"));
        if(!Set.of("en","bn").contains(language)) throw new IllegalArgumentException("Unsupported language");
        String market=str(request.get("marketId"));
        if(!market.isBlank()) id(market);
        var row=require(owner,chat);
        var history=turns(row);
        var previous=find(history,key);
        if(previous!=null) {
            if(!question.equals(previous.get("question"))) throw conflict();
            if(!Boolean.TRUE.equals(request.get("retry")) || !retryable(previous)) return row;
        } else {
            if(history.size()>=100) throw new InputProblem("CHAT_FULL",Map.of());
            if(history.stream().anyMatch(turn->"PENDING".equals(turn.get("status"))&&!retryable(turn))) throw conflict();
        }

        String normalized=normalize(question);
        Focus explicit=focus(normalized);
        Focus focus=explicit==Focus.GENERAL?followUpFocus(normalized,history,key):explicit;
        Context context=contexts.load(owner,str(row.get("stockType")),str(row.get("stockId")),market,focus);
        var oldIndicators=map(row.get("contextMarkers"));
        var indicators=new LinkedHashMap<>(oldIndicators);
        context.changeIndicators().forEach((name,value)->indicators.put(name,str(value)));
        boolean changed=context.changeIndicators().entrySet().stream().anyMatch(change->
            oldIndicators.containsKey(change.getKey()) && !Objects.equals(oldIndicators.get(change.getKey()),str(change.getValue())));
        Object oldQuantity=map(row.get("context")).get("quantityKg");
        Object intent=previous==null?request.get("intent"):previous.get("intent");
        if(parseIntent(intent)==null) intent=null;
        String attempt=UUID.randomUUID().toString();
        var turn=data("id",key,"attempt",attempt,"question",question,"language",language,
            "sentAt",previous==null?clock.instant().toString():previous.get("sentAt"),
            "requestAt",clock.instant().toString(),"status","PENDING","contextAt",clock.instant().toString(),
            "contextChanged",changed,"previousQuantityKg",changed?oldQuantity:null,
            "quantityKg",context.facts().get("quantityKg"),"bookmarked",false,"intent",intent,"focus",focus.name());
        if(previous!=null) history.set(history.indexOf(previous),turn);else history.add(turn);
        row.put("context",context.facts());
        row.put("marketId",market);
        row.put("contextMarkers",indicators);
        row.remove("changeKey");
        advance(owner,row);

        Map<String,Object> reply;
        try {
            reply=answer(owner,language,question,normalized,intent,focus,explicit,context,history,key);
        } catch(ProviderFailure error) {
            reply=data("status","FAILED","reason",safeFailure(error.getStatus()));
        } catch(InputProblem error) {
            reply=data("status","FAILED","reason",safeFailure(error.code()));
        } catch(RuntimeException error) {
            java.util.logging.Logger.getLogger("StockPilot").warning("Product chat answer: "+error.getClass().getSimpleName());
            reply=data("status","FAILED","reason","CHAT_INTERNAL_ERROR");
        }
        var current=require(owner,chat);
        var completed=find(turns(current),key);
        if(completed==null || !attempt.equals(completed.get("attempt"))) return current;
        // Recheck ownership and binding after the provider call. The stored answer retains its original snapshot.
        try { contexts.load(owner,str(current.get("stockType")),str(current.get("stockId")),"",Focus.INVENTORY); }
        catch (InputProblem issue) {
            if (!"CHAT_CONTEXT_FAILED".equals(issue.code())) throw issue;
            reply=data("status","FAILED","reason",issue.code());
        }
        completed.putAll(reply);
        completed.put("answeredAt",clock.instant().toString());
        advance(owner,current);
        return current;
    }

    private Map<String,Object> answer(String actor,String language,String question,String normalized,Object requestedIntent,
                                     Focus focus,Focus explicit,Context context,List<Map<String,Object>> history,String key) {
        if(INSTRUCTIONS.matcher(question).find() || LINK.matcher(question).find() || clearlyUnrelated(normalized))
            return status("UNRELATED");
        String other=otherCrop(normalized,context);
        if(other!=null && independentRequest(normalized))
            return data("status","OTHER_PRODUCT","otherProduct",other);
        if(depleted(context.facts().get("quantityKg")) && focus!=Focus.INVENTORY) return status("DEPLETED");

        Intent fallback=parseIntent(requestedIntent);
        List<Map<String,Object>> prior=new ArrayList<>();
        Map<String,Object> older=Map.of();
        for(int index=history.size()-1;index>=0;index--) {
            var turn=history.get(index);
            if(key.equals(turn.get("id")) || !Set.of("ANSWERED","CLARIFY").contains(turn.get("status")) || str(turn.get("answer")).isBlank()) continue;
            if(prior.size()>=recentLimit) {
                older=olderTopic(turn);
                break;
            }
            prior.add(0,turn);
        }

        var evidence=selectEvidence(context,focus);
        var input=data("question",question,"selectedProduct",context.facts().get("product"),
            "facts",providerFacts(context,focus),"topicHint",focus.name(),
            "otherCropMention",other,"evidenceAvailable",new ArrayList<>(evidence.keySet()));
        var messages=new ArrayList<Map<String,Object>>();
        for(var turn:prior) {
            messages.add(data("role","user","text",turn.get("question")));
            messages.add(data("role","model","text",turn.get("answer")));
        }
        input.put("history",messages);
        while(input.toString().length()>contextLimit && !messages.isEmpty()) {
            older=olderTopic(prior.remove(0));
            messages.subList(0,2).clear();
        }
        if(!older.isEmpty()) {
            input.put("earlierDiscussion",older);
            if(input.toString().length()>contextLimit) input.remove("earlierDiscussion");
        }
        if(input.toString().length()>contextLimit) return data("status","FAILED","reason","CONTEXT_TOO_LARGE");
        try {
            var raw=provider.reply(actor,language,input);
            String scope=str(raw.get("scope"));
            if(!Set.of("scope","answer","topic","cards","followUps").containsAll(raw.keySet()) || !SCOPES.contains(scope))
                throw new ProviderFailure("INVALID_RESPONSE");
            if("OTHER_PRODUCT".equals(scope)) return other==null?status("CLARIFY"):data("status",scope,"otherProduct",other);
            if("UNRELATED".equals(scope)) return status(scope);

            String text=raw.containsKey("answer")?output(raw.get("answer"),responseLimit):"";
            if("PRODUCT".equals(scope) && text.isBlank()) throw new ProviderFailure("INVALID_RESPONSE");
            if(clearlyUnrelated(normalize(text))) throw new ProviderFailure("INVALID_RESPONSE");
            // Keep the explicit stock topic when the question asks for an authoritative figure.
            Focus responseFocus=explicit==Focus.GENERAL?declaredFocus(raw.get("topic"),focus):explicit;
            Set<String> allowed=cardTypes(responseFocus);
            var cards=new LinkedHashMap<String,Object>();
            if("PRODUCT".equals(scope)) for(Object item:array(raw.get("cards"),4)) {
                String card=str(item);
                if(!CARD_TYPES.contains(card)) throw new ProviderFailure("INVALID_RESPONSE");
                if(allowed.contains(card) && evidence.containsKey(card) &&
                    (focus!=Focus.CARE && focus!=Focus.GENERAL || has(normalized,"recorded","inspection history","last inspection","নথি","আগের পরীক্ষা"))) cards.put(card,evidence.get(card));
            }
            String requiredCard=switch(explicit) {
                case MONEY -> "VALUE";
                case MARKET -> "MARKET";
                case INVENTORY -> "QUANTITY";
                default -> "";
            };
            if("PRODUCT".equals(scope) && evidence.containsKey(requiredCard)) cards.putIfAbsent(requiredCard,evidence.get(requiredCard));

            var followUps=new LinkedHashSet<String>();
            for(Object candidate:array(raw.get("followUps"),3)) {
                try {
                    String follow=output(candidate,160);
                    if(!follow.isBlank() && !clearlyUnrelated(normalize(follow))) followUps.add(follow);
                } catch(ProviderFailure ignored) {
                    // An invalid optional chip must not discard an otherwise valid answer.
                }
            }
            return data("status","PRODUCT".equals(scope)?"ANSWERED":"CLARIFY","answer",text,
                "focus",responseFocus.name(),"followUps",new ArrayList<>(followUps),"cards",cards);
        } catch(ProviderFailure error) {
            if(Set.of("MISSING_OR_INVALID_KEY","DISABLED","PROVIDER_UNAVAILABLE","PROVIDER_TIMEOUT","PROVIDER_NETWORK_FAILURE",
                      "PROVIDER_AUTHENTICATION_FAILED","AI_KEY_REQUIRED","MODEL_NOT_CONFIGURED","AI_MODEL_UNAVAILABLE",
                      "AI_PROJECT_RESTRICTED","CREDENTIAL_STORAGE_UNAVAILABLE").contains(error.getStatus())
                && fallback!=null && suggestedQuestion(fallback,normalized)) {
                return data("status","LOCAL","reason",safeFailure(error.getStatus()),"intent",fallback.name(),
                    "cards",localCards(context,fallback));
            }
            return data("status","FAILED","reason",safeFailure(error.getStatus()));
        }
    }

    private static Map<String,Object> olderTopic(Map<String,Object> turn) {
        String question=str(turn.get("question"));
        return data("previousTopic",str(turn.get("focus")),"previousQuestion",
            question.substring(0,Math.min(question.length(),160)));
    }

    private static Map<String,Object> providerFacts(Context context,Focus focus) {
        var facts=new LinkedHashMap<>(context.facts());
        var storage=new LinkedHashMap<>(map(facts.get("storage")));
        storage.remove("name");
        storage.remove("packaging");
        if(focus!=Focus.STORAGE_COST) {
            storage.remove("rateBdt");
            storage.remove("extra30DaysBdt");
        }
        facts.remove("packaging");
        facts.remove("variety");
        if(!focus.needsFinances()) {
            facts.remove("financial");
            facts.remove("expenses");
            facts.remove("sales");
        }
        if(focus!=Focus.MARKET) facts.remove("market");
        if(focus==Focus.CARE || focus==Focus.STORAGE_COST || focus==Focus.GENERAL) facts.put("storage",storage);
        else {
            facts.remove("storage");
            facts.remove("condition");
            facts.remove("inspection");
        }
        return facts;
    }

    private static Map<String,Object> selectEvidence(Context context,Focus focus) {
        var selected=new LinkedHashMap<String,Object>();
        for(String card:cardTypes(focus)) {
            var available=map(context.evidence().get(card));
            if(!available.isEmpty() && (!"CONDITION".equals(card) || !"UNKNOWN".equals(available.get("condition"))))
                selected.put(card,available);
        }
        if(focus==Focus.INVENTORY) selected.put("QUANTITY",data("quantityKg",context.facts().get("quantityKg")));
        if(focus==Focus.MARKET) selected.putIfAbsent("MARKET",Map.of("available",false));
        return selected;
    }

    private static Set<String> cardTypes(Focus focus) {
        return switch(focus) {
            case CARE, GENERAL -> Set.of("CONDITION","STORAGE");
            case STORAGE_COST -> Set.of("STORAGE");
            case MONEY -> Set.of("VALUE");
            case MARKET -> Set.of("MARKET");
            case INVENTORY -> Set.of("QUANTITY");
            case OVERVIEW -> Set.of();
        };
    }

    private static Focus declaredFocus(Object value,Focus fallback) {
        try {
            Focus parsed=Focus.valueOf(str(value));
            return parsed==Focus.OVERVIEW?fallback:parsed;
        } catch(IllegalArgumentException invalid) { return fallback; }
    }

    private static Focus followUpFocus(String question,List<Map<String,Object>> history,String key) {
        if(question.length()>100 || !has(" "+question+" "," it","that","next","now","days","what if","এটা","ওটা","এখন","তাহলে","আর কত","করব","হলে"))
            return Focus.GENERAL;
        for(int index=history.size()-1;index>=0;index--) {
            var turn=history.get(index);
            if(!key.equals(turn.get("id")) && "ANSWERED".equals(turn.get("status")))
                return declaredFocus(turn.get("focus"),focus(normalize(str(turn.get("question")))));
        }
        return Focus.GENERAL;
    }

    private static Focus focus(String text) {
        if(has(text,"which market","market prices","market price","better return","কোন বাজার","বাজারদর","বাজার দর","বাজারে দাম","কোথায় বিক্রি")) return Focus.MARKET;
        if(has(text,"storage cost","storage fee","সংরক্ষণ ফি","সংরক্ষণের খরচ","গুদাম ভাড়া")) return Focus.STORAGE_COST;
        if(has(text,"profit","revenue","costs","expenses","purchase price","sell for","sell this product","when should i sell","কখন বিক্রি","বিক্রির সময়","income","লাভ","লোকসান","ক্ষতি","বিক্রির আয়","ক্রয়মূল্য","খরচ")) return Focus.MONEY;
        if(has(text,"how much stock","how much is left","remaining quantity","how many kilos","কত কেজি","কতটা বাকি","মজুত কত","পরিমাণ কত")) return Focus.INVENTORY;
        if(has(text,"colour","color","damage","mold","mould","odor","odour","moist","damp","ventilat","temperature","insect",
            "dry it","storage","care","store it","keep it","treatment","packaging","condition","রং","রঙ","বর্ণ","স্যাঁতসেঁতে",
            "আর্দ্র","গন্ধ","ছত্রাক","পোকা","গরম","তাপমাত্রা","বায়ু চলাচল","শুকা","শুকো","নষ্ট","ওষুধ","যত্ন","সংরক্ষণ","কতদিন","কত দিন")) return Focus.CARE;
        return Focus.GENERAL;
    }

    private static boolean suggestedQuestion(Intent intent,String question) {
        return switch(intent) {
            case CARE -> has(question,"how should i care for this product","এই পণ্যের যত্ন কীভাবে নেব");
            case CONDITION -> has(question,"what should i check about its condition","পণ্যের অবস্থা বুঝতে কী কী পরীক্ষা করব");
            case DURATION -> has(question,"how long might i be able to store it","পণ্যটি কত দিন সংরক্ষণ করা যেতে পারে");
            case COST -> has(question,"how can i reduce storage costs","সংরক্ষণের খরচ কীভাবে কমাতে পারি");
            case MARKET -> has(question,"which market may offer a better return","কোন বাজারে ভালো দাম পাওয়া যেতে পারে");
            case SELL -> has(question,"when should i sell this product","এই পণ্য কখন বিক্রি করব");
        };
    }

    private static boolean independentRequest(String text) {
        return !has(text,"beside","next to","near","with ","together","alongside","separate from","away from","compared",
            "versus","পাশে","কাছে","সঙ্গে","সাথে","একসঙ্গে","একসাথে","তুলনায়","থেকে আলাদা")
            && has(text,"how","should","price","tell me","can i","switch","কীভাবে","কিভাবে","কি করব","দাম","বলুন","বদল");
    }

    private static Map<String,Object> localCards(Context c,Intent i) {
        String key=switch(i) {case CARE,CONDITION -> "CONDITION";case DURATION,COST -> "STORAGE";case MARKET -> "MARKET";case SELL -> "VALUE";};
        Object value=c.evidence().get(key);
        return value==null?Map.of():Map.of(key,value);
    }
    private static Intent parseIntent(Object value) {
        if(value==null) return null;
        try {return Intent.valueOf(str(value));} catch(IllegalArgumentException error){return null;}
    }
    private static boolean clearlyUnrelated(String text) {
        return has(text,"write a program","python code","write code","politics","president","capital of","tell me a joke",
            "movie","football score","রাজনীতি","কৌতুক","সিনেমা","প্রোগ্রামিং","রাজধানী");
    }
    private static boolean has(String text,String... values) {
        for(String value:values) if(text.contains(value)) return true;
        return false;
    }
    private static String otherCrop(String text,Context c) {
        boolean own=false;
        String other=null;
        for(var entry:c.cropAliases().entrySet()) {
            for(String alias:entry.getValue()) {
                if(alias==null || alias.isBlank()) continue;
                String normalized=normalize(alias);
                String pattern=Pattern.quote(normalized);
                if(normalized.matches("[a-z ]+")) {
                    pattern+=normalized.endsWith("o")?"(?:es|s)?":"s?";
                }
                // Explicit Unicode categories work on Android ICU and desktop Java without (?U).
                if(!Pattern.compile("(?<![\\p{L}\\p{M}])"+pattern+"(?![\\p{L}\\p{M}])").matcher(text).find()) continue;
                if(entry.getKey().equals(c.productKey())) own=true;else if(other==null || alias.length()>other.length()) other=alias;
            }
        }
        if(own && !has(text,"instead","switch","forget","বদলে","বাদ দিয়ে")) return null;
        return other;
    }
    private static String output(Object value,int limit) {
        if(!(value instanceof String text) || text.length()>limit || LINK.matcher(text).find() || INSTRUCTIONS.matcher(text).find()
            || Pattern.compile("[\\p{N}৳$€£]").matcher(text).find()) throw new ProviderFailure("INVALID_RESPONSE");
        return text.strip();
    }
    private static List<?> array(Object value,int max) {
        if(value==null) return List.of();
        if(!(value instanceof List<?> list) || list.size()>max) throw new ProviderFailure("INVALID_RESPONSE");
        return list;
    }
    private static String safeFailure(String reason) {
        return switch(reason) {
            case "DISABLED","MISSING_OR_INVALID_KEY","AI_CONFIGURATION_REQUIRED","AI_KEY_REQUIRED",
                 "MODEL_NOT_CONFIGURED","CREDENTIAL_STORAGE_UNAVAILABLE" -> "CONFIGURATION";
            case "PROVIDER_RATE_LIMITED","RATE_LIMITED" -> "QUOTA";
            case "PROVIDER_AUTHENTICATION_FAILED","AI_PROJECT_RESTRICTED","AI_MODEL_UNAVAILABLE",
                 "AI_GENERATION_UNSUPPORTED","PROVIDER_REQUEST_REJECTED","PROVIDER_TIMEOUT","PROVIDER_NETWORK_FAILURE",
                 "PROVIDER_UNAVAILABLE","INVALID_RESPONSE","CONTEXT_TOO_LARGE","CHAT_CONTEXT_FAILED" -> reason;
            default -> "UNAVAILABLE";
        };
    }
    private boolean retryable(Map<String,Object> turn) {
        return "FAILED".equals(turn.get("status")) || ("PENDING".equals(turn.get("status")) &&
            Instant.parse(str(turn.get("requestAt"))).plus(ABANDONED).isBefore(clock.instant()));
    }
    private static boolean depleted(Object quantity) {
        try {return new BigDecimal(str(quantity)).signum()==0;} catch(NumberFormatException e){return false;}
    }
    private static String normalize(String value) {
        return Normalizer.normalize(value,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip();
    }
    private static String id(String id) {
        if(!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException("Invalid record reference");
        return id;
    }
    private static void checkType(String type) {
        if(!Set.of("OWNED","BATCH").contains(type)) throw new IllegalArgumentException("Choose an owned product record");
    }
    private static String clean(Object value,int max) {
        String result=str(value).strip();
        if(result.length()>max || result.codePoints().anyMatch(c->Character.isISOControl(c) && c!='\n' && c!='\t')) throw new IllegalArgumentException("Text exceeds the supported limits");
        return result;
    }
    public static String str(Object value) {return value==null?"":value.toString();}
    public static Map<String,Object> data(Object... values) {
        Map<String,Object> out=new LinkedHashMap<>();
        for(int i=0;i<values.length;i+=2) if(values[i+1]!=null) out.put((String)values[i],values[i+1]);
        return out;
    }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> map(Object value) {
        return value instanceof Map<?,?>?(Map<String,Object>)value:Map.of();
    }
    @SuppressWarnings("unchecked")
    private static List<Map<String,Object>> turns(Map<String,Object> row) {return (List<Map<String,Object>>)row.get("turns");}
    private static Map<String,Object> find(List<Map<String,Object>> turns,String key) {
        for(var turn:turns) if(key.equals(turn.get("id")))return turn;
        return null;
    }
    private static Map<String,Object> metadata(Map<String,Object> row) {
        Map<String,Object> view=new LinkedHashMap<>(row);view.remove("turns");view.remove("context");view.remove("changeKey");view.remove("contextMarkers");return view;
    }
    private static Map<String,Object> status(String state) {return data("status",state);}
    private static InputProblem conflict(){return new InputProblem("CHAT_CHANGED",Map.of());}
    private void advance(String owner,Map<String,Object> row) {
        int previous=((Number)row.get("version")).intValue();
        row.put("version",previous+1);row.put("updatedAt",clock.instant().toString());
        if(!save(owner,row,previous)) throw conflict();
    }
    private void prune() {
        Instant expiry=clock.instant().minus(TEMPORARY_TTL);
        memory.values().removeIf(entry->Instant.parse(str(entry.value.get("updatedAt"))).isBefore(expiry));
    }
    private Map<String,Object> require(String owner,String id) {
        id(id);
        synchronized(memory) {
            prune();
            var temp=memory.get(id);
            if(temp!=null && temp.owner.equals(owner)) return copy(temp.value);
        }
        var row=storage.load(owner,id);
        if(row==null) throw new InputProblem("CHAT_NOT_FOUND",Map.of());
        return row;
    }
    private boolean save(String owner,Map<String,Object> row,int expected) {
        if(!Boolean.TRUE.equals(row.get("temporary"))) return storage.save(owner,row,expected);
        synchronized(memory) {
            prune();
            String id=str(row.get("id"));
            var current=memory.get(id);
            if(expected<0 && current==null && memory.size()<120) {memory.put(id,new Temporary(owner,copy(row)));return true;}
            if(current==null || !current.owner.equals(owner) || ((Number)current.value.get("version")).intValue()!=expected)return false;
            memory.put(id,new Temporary(owner,copy(row)));return true;
        }
    }
    private static Map<String,Object> copy(Map<String,Object> row) {
        var result=new LinkedHashMap<>(row);
        List<Map<String,Object>> copied=new ArrayList<>();
        for(var turn:turns(row)) copied.add(new LinkedHashMap<>(turn));
        result.put("turns",copied);
        return result;
    }
}
