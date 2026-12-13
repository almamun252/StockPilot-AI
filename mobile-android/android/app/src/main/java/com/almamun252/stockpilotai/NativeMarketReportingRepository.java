package com.almamun252.stockpilotai;

import android.database.Cursor;
import bd.edu.diu.stockpilot.infrastructure.market.SqlMarketReportingRepository;
import java.util.*;
import java.util.function.Supplier;
import org.json.*;

final class NativeMarketReportingRepository extends SqlMarketReportingRepository {
  final LocalStore store;

  NativeMarketReportingRepository(LocalStore store) {
    this.store = store;
  }

  @Override
  protected List<Map<String, Object>> query(String sql, Object... values) {
    String[] args = new String[values.length];
    for (int i = 0; i < values.length; i++)
      args[i] = values[i] == null ? null : values[i].toString();
    List<Map<String, Object>> result = new ArrayList<>();
    try (Cursor rows = store.getReadableDatabase().rawQuery(sql, args)) {
      while (rows.moveToNext()) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < rows.getColumnCount(); i++)
          row.put(
              rows.getColumnName(i),
              rows.isNull(i)
                  ? null
                  : rows.getType(i) == Cursor.FIELD_TYPE_INTEGER
                      ? rows.getLong(i)
                      : rows.getString(i));
        result.add(row);
      }
    }
    return result;
  }

  @Override
  protected void execute(String sql, Object... values) {
    store.getWritableDatabase().execSQL(sql, values);
  }

  @Override
  protected String encode(Object value) {
    return new JSONObject((Map<?, ?>) value).toString();
  }

  @Override
  protected Map<String, Object> decode(String value) {
    try {
      return Json.map(new JSONObject(value));
    } catch (Exception e) {
      throw new IllegalStateException("Invalid stored reporting result", e);
    }
  }

  @Override
  public <T> T transaction(Supplier<T> action) {
    var db = store.getWritableDatabase();
    db.beginTransaction();
    try {
      T value = action.get();
      db.setTransactionSuccessful();
      return value;
    } finally {
      db.endTransaction();
    }
  }

  @Override
  protected long activeRepresentatives() {
    long count = 0;
    try (Cursor rows = store.getReadableDatabase().rawQuery("SELECT data FROM users", null)) {
      while (rows.moveToNext()) {
        try {
          var user = new JSONObject(rows.getString(0));
          if (user.optString("role").equals("MARKET_REPRESENTATIVE")
              && user.optString("status").equals("ACTIVE")) count++;
        } catch (Exception error) {
          throw new IllegalStateException("Invalid account record", error);
        }
      }
    }
    return count;
  }

  @Override
  public Map<String, Object> user(String id) {
    try {
      return Json.map(store.user(id));
    } catch (Exception e) {
      throw new IllegalArgumentException("Account unavailable");
    }
  }

  @Override
  public List<Map<String, Object>> catalog(String kind) {
    try {
      if (!Set.of("markets", "products", "product-categories").contains(kind))
        throw new IllegalArgumentException("Unknown catalog");
      List<Map<String, Object>> result = new ArrayList<>();
      for (JSONObject data : store.all(kind)) {
        Map<String, Object> row = Json.map(data);
        decorate(kind, row);
        result.add(row);
      }
      return result;
    } catch (Exception e) {
      throw new IllegalStateException("Catalog unavailable", e);
    }
  }
}
