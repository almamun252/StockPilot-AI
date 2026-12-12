package com.almamun252.stockpilotai;

import android.content.*;
import android.database.Cursor;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.json.*;

final class LocalAuth {
  private final LocalStore store;
  private final SharedPreferences preferences;
  private int failed;
  private long blockedUntil;

  LocalAuth(Context context, LocalStore store) {
    this.store = store;
    preferences = context.getSharedPreferences("native-session", Context.MODE_PRIVATE);
  }

  private String secret(JSONObject body, String key) throws Exception {
    String value = body.getString(key);
    if (value.isEmpty() || value.length() > 128)
      throw new NativeFailure(400, "Password must contain 1�128 characters");
    return value;
  }

  String digest(String text) throws Exception {
    return android.util.Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)),
        android.util.Base64.NO_WRAP);
  }

  JSONObject current() throws Exception {
    String token = preferences.getString("session", "");
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery(
                "SELECT user_id,revision,expires_at FROM sessions WHERE token=?",
                new String[] {digest(token)})) {
      if (!cursor.moveToFirst() || cursor.getLong(2) < System.currentTimeMillis())
        throw new NativeFailure(401, "Sign in to your local account");
      JSONObject user = store.user(cursor.getString(0));
      if (!user.optString("status").equals("ACTIVE")
          || user.optLong("authenticationVersion") != cursor.getLong(1))
        throw new NativeFailure(401, "Local session has expired");
      return user;
    }
  }

  JSONObject login(JSONObject body) throws Exception {
    if (blockedUntil > System.currentTimeMillis())
      throw new NativeFailure(429, "Please wait before trying again");
    String email = Json.text(body, "email"), password = secret(body, "password");
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery("SELECT id,password_hash FROM users WHERE email=?", new String[] {email})) {
      if (!cursor.moveToFirst() || !Passwords.matches(password, cursor.getString(1))) {
        if (++failed >= 5) {
          blockedUntil = System.currentTimeMillis() + 30000;
          failed = 0;
        }
        throw new NativeFailure(401, "Email or password is incorrect");
      }
      JSONObject user = store.user(cursor.getString(0));
      if (!user.optString("status").equals("ACTIVE"))
        throw new NativeFailure(403, "Administrator activation is required");
      failed = 0;
      String token = LocalStore.id() + LocalStore.id();
      store
          .getWritableDatabase()
          .execSQL(
              "INSERT INTO sessions VALUES(?,?,?,?)",
              new Object[] {
                digest(token),
                user.getString("id"),
                user.optLong("authenticationVersion"),
                System.currentTimeMillis() + 8 * 3600000L
              });
      preferences.edit().putString("session", token).commit();
      return user;
    }
  }

  JSONObject register(JSONObject body) throws Exception {
    String role = body.optString("role");
    if (!Set.of("FARMER", "TRADER").contains(role))
      throw new NativeFailure(403, "Choose farmer or trader registration");
    return create(body, role, "PENDING");
  }

  JSONObject create(JSONObject body, String role, String status) throws Exception {
    String password = secret(body, "password");
    if (password.length() < 6 || password.length() > 128)
      throw new NativeFailure(400, "Use 6–128 password characters for this local demo");
    String email = Json.text(body, "email").toLowerCase(Locale.ROOT);
    if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
      throw new NativeFailure(400, "Invalid email");
    JSONObject user =
        Json.obj(
            "id",
            LocalStore.id(),
            "email",
            email,
            "displayName",
            Json.text(body, "displayName"),
            "role",
            role,
            "status",
            status,
            "phone",
            body.optString("phone"),
            "address",
            body.optString("address"),
            "authenticationVersion",
            0);
    ContentValues values = new ContentValues();
    values.put("id", user.getString("id"));
    values.put("email", email);
    values.put("password_hash", Passwords.hash(password));
    values.put("data", user.toString());
    store.getWritableDatabase().insertOrThrow("users", null, values);
    return user;
  }

  void update(JSONObject user) throws Exception {
    ContentValues values = new ContentValues();
    values.put("data", user.toString());
    values.put("revision", user.optLong("authenticationVersion"));
    store
        .getWritableDatabase()
        .update("users", values, "id=?", new String[] {user.getString("id")});
  }

  void logout() throws Exception {
    String token = preferences.getString("session", "");
    store.getWritableDatabase().delete("sessions", "token=?", new String[] {digest(token)});
    preferences.edit().clear().commit();
  }

  void password(JSONObject user, JSONObject body) throws Exception {
    String old = secret(body, "currentPassword"), next = secret(body, "newPassword");
    if (next.length() < 6 || next.length() > 128)
      throw new NativeFailure(400, "Use 6–128 password characters");
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery(
                "SELECT password_hash FROM users WHERE id=?",
                new String[] {user.getString("id")})) {
      cursor.moveToFirst();
      if (!Passwords.matches(old, cursor.getString(0)))
        throw new NativeFailure(403, "Current password is incorrect");
    }
    ContentValues values = new ContentValues();
    values.put("password_hash", Passwords.hash(next));
    store
        .getWritableDatabase()
        .update("users", values, "id=?", new String[] {user.getString("id")});
    user.put("authenticationVersion", user.optLong("authenticationVersion") + 1);
    update(user);
    store
        .getWritableDatabase()
        .delete("sessions", "user_id=?", new String[] {user.getString("id")});
    preferences.edit().clear().commit();
  }
}
