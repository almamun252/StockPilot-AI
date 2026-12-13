package com.almamun252.stockpilotai;

import android.net.Uri;
import android.view.Window;
import android.view.WindowManager;
import java.util.Locale;

/** Window-only policy. Only an explicitly opted-in demo may capture noncredential screens. */
final class CaptureProtection {
  private final Window window;
  private final boolean demoCaptureEnabled;
  private boolean foreground;

  CaptureProtection(Window window, boolean demoCaptureEnabled) {
    this.window = window;
    this.demoCaptureEnabled = demoCaptureEnabled;
    protect();
  }

  static boolean trusted(String url) {
    if (url == null) return false;
    Uri uri = Uri.parse(url);
    return "https".equals(uri.getScheme())
        && "localhost".equals(uri.getHost())
        && uri.getUserInfo() == null
        && (uri.getPort() == -1 || uri.getPort() == 443);
  }

  static boolean credentialRoute(String url) {
    if (!trusted(url)) return true;
    String path = Uri.parse(url).getPath();
    if (path == null) return true;
    path = path.toLowerCase(Locale.ROOT);
    for (String protectedPath :
        new String[] {"/login", "/register", "/profile", "/users", "/settings/ai"}) {
      if (path.equals(protectedPath) || path.startsWith(protectedPath + "/")) return true;
    }
    return false;
  }

  void protect() {
    if ((window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) == 0)
      window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  }

  void foreground(boolean active) {
    foreground = active;
    // Resuming waits for a fresh trusted DOM report; recents/background remain protected.
    protect();
  }

  void update(String url, boolean credentialInputsPresent) {
    if (!demoCaptureEnabled
        || !foreground
        || !trusted(url)
        || credentialRoute(url)
        || credentialInputsPresent) {
      protect();
    } else if ((window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
  }
}
