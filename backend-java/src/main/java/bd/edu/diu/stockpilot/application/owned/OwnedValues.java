package bd.edu.diu.stockpilot.application.owned;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.util.*;
public final class OwnedValues {
    private OwnedValues() {
    }
    public static Map<String,Object> fields(Object... pairs) {
        Map<String,Object> result=new LinkedHashMap<>();
        for(int index=0;
        index<pairs.length;
        index+=2) result.put((String)pairs[index],pairs[index+1]);
        return result;
    }
    public static long number(Map<String,Object> row,String key) {
        return ((Number)row.get(key)).longValue();
    }
    public static BigDecimal amount(Map<String,Object> row,String key) {
        return row.get(key)==null?null:BigDecimal.valueOf(number(row,key),2);
    }
    public static BigDecimal quantity(Map<String,Object> row,String key) {
        return BigDecimal.valueOf(number(row,key),3);
    }
    public static Long money(BigDecimal value) {
        return value==null?null:Checks.money(value).movePointRight(2).longValueExact();
    }
    public static BigDecimal required(BigDecimal value,String name) {
        if(value==null) throw new IllegalArgumentException(name+" is required");
        return value;
    }
    public static long grams(BigDecimal value) {
        return Checks.quantity(required(value,"Quantity")).movePointRight(3).longValueExact();
    }
    public static Long measurement(BigDecimal value,BigDecimal minimum,BigDecimal maximum) {
        if(value==null) return null;
        if(value.compareTo(minimum)<0 || value.compareTo(maximum)>0) throw new IllegalArgumentException("Measurement outside allowed range");
        return value.movePointRight(2).longValueExact();
    }
    public static String decimal(BigDecimal value) {
        return value==null?null:value.toPlainString();
    }
    public static String id() {
        return UUID.randomUUID().toString();
    }
}
