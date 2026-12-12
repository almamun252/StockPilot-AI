package com.almamun252.stockpilotai;

import android.database.Cursor;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class NativeVault {
  private final LocalStore store;
  private static final String ALIAS = "StockPilotPersonalGemini";

  NativeVault(LocalStore store) {
    this.store = store;
  }

  private SecretKey key() throws Exception {
    KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
    keys.load(null);
    if (!keys.containsAlias(ALIAS)) {
      KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
      generator.init(
          new KeyGenParameterSpec.Builder(
                  ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
              .setKeySize(256)
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setRandomizedEncryptionRequired(true)
              .build());
      generator.generateKey();
    }
    return (SecretKey) keys.getKey(ALIAS, null);
  }

  boolean configured(String owner) {
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery("SELECT 1 FROM credentials WHERE owner=?", new String[] {owner})) {
      return cursor.moveToFirst();
    }
  }

  void save(String owner, String value) throws Exception {
    if (!value.matches("[A-Za-z0-9_-]{16,512}"))
      throw new NativeFailure(400, "Enter a valid API key without spaces");
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key());
    cipher.updateAAD(owner.getBytes(StandardCharsets.UTF_8));
    String
        encrypted =
            Base64.encodeToString(
                cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP),
        iv = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP);
    store
        .getWritableDatabase()
        .execSQL(
            "INSERT INTO credentials VALUES(?,?,?) ON CONFLICT(owner) DO UPDATE SET"
                + " encrypted=excluded.encrypted,iv=excluded.iv",
            new Object[] {owner, encrypted, iv});
  }

  String read(String owner) throws Exception {
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery("SELECT encrypted,iv FROM credentials WHERE owner=?", new String[] {owner})) {
      if (!cursor.moveToFirst()) return null;
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.DECRYPT_MODE,
          key(),
          new GCMParameterSpec(128, Base64.decode(cursor.getString(1), 0)));
      cipher.updateAAD(owner.getBytes(StandardCharsets.UTF_8));
      return new String(
          cipher.doFinal(Base64.decode(cursor.getString(0), 0)), StandardCharsets.UTF_8);
    }
  }

  void remove(String owner) {
    store.getWritableDatabase().delete("credentials", "owner=?", new String[] {owner});
  }
}
