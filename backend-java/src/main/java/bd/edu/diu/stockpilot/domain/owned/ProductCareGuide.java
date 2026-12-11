package bd.edu.diu.stockpilot.domain.owned;
import java.util.*;
import java.util.regex.Pattern;
/** Validated provider output, never a scientific certificate or an inventory command. */
public final class ProductCareGuide {
    private static final Set<String> TOPICS=Set.of("DURATION","ENVIRONMENT","TEMPERATURE","HUMIDITY","VENTILATION","CARE","INSPECTION","WARNING","OPERATIONS","EXPENSES","MARKET","CONDITION");
    private static final Pattern UNSAFE=Pattern.compile("(?iu)(formalin|formaldehyde|pesticide|fumigant|bleach|chemical treatment|guarantee|safe to (eat|consume)|ফরমালিন|কীটনাশক|বিষমুক্ত|নিশ্চিত নিরাপদ|খাওয়া নিরাপদ|ক্লোরিন)");
    private final List<Map<String,String>> items;
    private final String duration;
    private final List<String> uncertainty;
    public ProductCareGuide(Map<String,Object> response,boolean care,boolean contextKnown) {
        if(!response.keySet().equals(Set.of("items","duration","uncertainty"))) throw new IllegalArgumentException("Unexpected guidance fields");
        if(!(response.get("items") instanceof List<?> raw) || raw.size()<(care?5:3) || raw.size()>(care?8:5)) throw new IllegalArgumentException("Guidance must be concise and structured");
        List<Map<String,String>> tips=new ArrayList<>();
        for(Object value:raw) {
            if(!(value instanceof Map<?,?> row) || !row.keySet().equals(Set.of("topic","text"))) throw new IllegalArgumentException("Invalid guidance item");
            String topic=String.valueOf(row.get("topic")),text=bounded(row.get("text"),180);
            if(!TOPICS.contains(topic) || !care && text.matches(".*[0-9০-৯].*")) throw new IllegalArgumentException("Unsupported guidance content");
            if(care && !contextKnown && topic.equals("DURATION")) text="Specific duration unavailable: product variety, condition or environment is unknown.";
            tips.add(Map.of("topic",topic,"text",text));
        }
        this.items=List.copyOf(tips);
        this.duration=care&&contextKnown?bounded(response.get("duration"),140):"UNAVAILABLE";
        if(!(response.get("uncertainty") instanceof List<?> notes)||notes.isEmpty()||notes.size()>3) throw new IllegalArgumentException("Uncertainty notes required");
        List<String> warnings=new ArrayList<>();
        for(Object note:notes) warnings.add(bounded(note,180));
        if(care&&!contextKnown) warnings.add("Specific duration unavailable: product variety, condition or environment is unknown.");
        this.uncertainty=List.copyOf(warnings);
    }
    private String bounded(Object value,int maximum) {
        if(!(value instanceof String text)||text.isBlank()||text.length()>maximum||text.contains("\n")||UNSAFE.matcher(text).find()||text.contains("http")||text.matches(".*[<>].*")) throw new IllegalArgumentException("Unacceptable guidance text");
        return text;
    }
    public List<Map<String,String>> getItems() {
        return items;
    }
    public String getDuration() {
        return duration;
    }
    public List<String> getUncertainty() {
        return uncertainty;
    }
}
