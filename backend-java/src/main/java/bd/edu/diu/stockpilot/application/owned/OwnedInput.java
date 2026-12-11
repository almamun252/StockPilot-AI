package bd.edu.diu.stockpilot.application.owned;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
/** Explicit input allowlist; unknown measurements stay null rather than becoming zero. */
public final class OwnedInput {
    private final Map<String,Object> values;
    public OwnedInput(Map<String,Object> values, String... allowed) {
        if (values == null || !Set.of(allowed).containsAll(values.keySet())) throw new IllegalArgumentException("Unsupported input field");
        this.values = new LinkedHashMap<>(values);
    }
    public String text(String name, int maximum, boolean required) {
        Object value = values.get(name);
        if (value == null || value.toString().isBlank()) {
            if (required) throw new IllegalArgumentException(name + " is required");
            return null;
        }
        if (!(value instanceof String) || value.toString().length() > maximum) throw new IllegalArgumentException("Invalid " + name);
        return value.toString().strip();
    }
    public BigDecimal decimal(String name) {
        String value = text(name, 32, false);
        if (value == null) return null;
        if (!value.matches("-?[0-9]{1,13}(\\.[0-9]{1,6})?")) throw new IllegalArgumentException("Invalid decimal " + name);
        return new BigDecimal(value);
    }
    public boolean flag(String name) {
        Object value = values.get(name);
        if (value != null && !(value instanceof Boolean)) throw new IllegalArgumentException("Invalid " + name);
        return Boolean.TRUE.equals(value);
    }
    public LocalDate date(String name, boolean required) {
        String value = text(name,10,required);
        return value == null ? null : LocalDate.parse(value);
    }
    public Map<String,Object> values() {
        return Collections.unmodifiableMap(values);
    }
}
