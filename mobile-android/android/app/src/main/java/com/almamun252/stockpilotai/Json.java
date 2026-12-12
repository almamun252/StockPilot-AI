package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.util.*;
import org.json.*;

final class Json {
  static JSONObject obj(Object... pairs) throws JSONException {
    JSONObject result = new JSONObject();
    for (int i = 0; i < pairs.length; i += 2)
      result.put((String) pairs[i], pairs[i + 1] == null ? JSONObject.NULL : pairs[i + 1]);
    return result;
  }

  static String nullable(JSONObject value, String key) throws JSONException {
    return value.isNull(key) ? null : value.getString(key);
  }

  static boolean flag(JSONObject value, String key) {
    return value.optBoolean(key) || value.optInt(key) == 1;
  }

  static String text(JSONObject body, String key) {
    String value = body.optString(key, "").strip();
    if (value.isEmpty() || value.length() > 500)
      throw new NativeFailure(400, key + " is required (maximum 500 characters)");
    return value;
  }

  static BigDecimal decimal(JSONObject body, String key) {
    if (body.isNull(key) || !body.has(key)) return null;
    try {
      return new BigDecimal(body.get(key).toString());
    } catch (Exception e) {
      throw new NativeFailure(400, "Invalid decimal: " + key);
    }
  }

  static BigDecimal quantity(JSONObject body, String key) {
    BigDecimal value = decimal(body, key);
    if (value == null) throw new NativeFailure(400, key + " is required");
    return Checks.quantity(value);
  }

  static BigDecimal money(JSONObject body, String key) {
    BigDecimal value = decimal(body, key);
    return value == null ? null : Checks.money(value);
  }

  static BigDecimal sum(BigDecimal... values) {
    BigDecimal result = BigDecimal.ZERO;
    for (var value : values) if (value != null) result = result.add(value);
    return result;
  }

  static String string(BigDecimal value) {
    return value == null ? null : value.toPlainString();
  }

  static BigDecimal paisa(JSONObject row, String key) {
    return row.isNull(key) || !row.has(key) ? null : BigDecimal.valueOf(row.optLong(key), 2);
  }

  static long paisa(BigDecimal value) {
    return Checks.money(value).movePointRight(2).longValueExact();
  }

  static BigDecimal kg(JSONObject row) {
    return BigDecimal.valueOf(row.optLong("remaining_grams"), 3);
  }

  static long grams(BigDecimal value) {
    return Checks.quantity(value).movePointRight(3).longValueExact();
  }

  static JSONArray array(Collection<?> values) {
    return new JSONArray(values);
  }

  static Map<String, Object> map(JSONObject value) throws Exception {
    Map<String, Object> result = new LinkedHashMap<>();
    for (String key : LocalStore.keys(value)) {
      Object item = value.get(key);
      if (item == JSONObject.NULL) item = null;
      if (item instanceof JSONObject object) item = map(object);
      else if (item instanceof JSONArray array) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
          Object element = array.get(i);
          list.add(element instanceof JSONObject o ? map(o) : element);
        }
        item = list;
      }
      result.put(key, item);
    }
    return result;
  }
}
