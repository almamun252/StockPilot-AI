package bd.edu.diu.stockpilot.repository;
import java.util.Map;
/** Runtime polymorphism permits a bounded Gemini adapter or a deterministic test double. */
public interface ProductCareProvider {
    Map<String,Object> guide(Map<String,Object> context,String language,String purpose);
}
