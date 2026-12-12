package com.almamun252.stockpilotai;

import android.util.Base64;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Local PBKDF2 authentication, independent of desktop Argon2 infrastructure. */
final class Passwords {
  private static final int ITERATIONS = 210000;

  static String hash(String password) throws Exception {
    byte[] salt = new byte[16];
    new SecureRandom().nextBytes(salt);
    return ITERATIONS
        + ":"
        + Base64.encodeToString(salt, Base64.NO_WRAP)
        + ":"
        + Base64.encodeToString(derive(password, salt, ITERATIONS), Base64.NO_WRAP);
  }

  static boolean matches(String password, String encoded) throws Exception {
    String[] parts = encoded.split(":");
    return MessageDigest.isEqual(
        derive(password, Base64.decode(parts[1], 0), Integer.parseInt(parts[0])),
        Base64.decode(parts[2], 0));
  }

  private static byte[] derive(String password, byte[] salt, int iterations) throws Exception {
    PBEKeySpec input = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
          .generateSecret(input)
          .getEncoded();
    } finally {
      input.clearPassword();
    }
  }
}
