package com.almamun252.stockpilotai;

import static org.junit.Assert.*;

import android.app.Activity;
import android.view.WindowManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class CaptureProtectionTest {
  private boolean secure(Activity activity) {
    return (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)
        != 0;
  }

  @Test
  public void demoCapturesOrdinaryScreensButProtectsCredentialsAndBackground() {
    try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
      var activity = controller.get();
      var policy = new CaptureProtection(activity.getWindow(), true);
      assertTrue(secure(activity));
      policy.foreground(true);
      for (String path :
          new String[] {"/", "/prices", "/inventory", "/update-prices", "/market-history"}) {
        policy.update("https://localhost" + path, false);
        assertFalse(path, secure(activity));
      }
      for (String path :
          new String[] {
            "/login",
            "/register",
            "/profile",
            "/users",
            "/users/create",
            "/settings/ai",
            "/Settings/AI?tab=key"
          }) {
        policy.update("https://localhost" + path, false);
        assertTrue(path, secure(activity));
      }
      policy.update("https://localhost/", true);
      assertTrue(secure(activity));
      policy.update("https://localhost/", false);
      assertFalse(secure(activity));
      policy.foreground(false);
      policy.update("https://localhost/", false);
      assertTrue(secure(activity));
      policy.foreground(true);
      assertTrue(secure(activity));
    }
  }

  @Test
  public void productionNeverAllowsCaptureEvenOnOrdinaryPages() {
    try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
      var activity = controller.get();
      var policy = new CaptureProtection(activity.getWindow(), false);
      policy.foreground(true);
      policy.update("https://localhost/", false);
      assertTrue(secure(activity));
      policy.update("https://localhost/settings/ai", false);
      assertTrue(secure(activity));
    }
  }

  @Test
  public void missingOrUntrustedOriginKeepsProtection() {
    try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
      var activity = controller.get();
      var policy = new CaptureProtection(activity.getWindow(), true);
      policy.foreground(true);
      for (String url :
          new String[] {
            null,
            "about:blank",
            "http://localhost/",
            "https://localhost.evil/",
            "https://localhost:9000/",
            "https://user@localhost/"
          }) {
        policy.update(url, false);
        assertTrue(String.valueOf(url), secure(activity));
      }
    }
  }

  @Test
  public void onlyExplicitDemoBuildOptsIn() {
    assertEquals("demo".equals(BuildConfig.BUILD_TYPE), BuildConfig.DEMO_SCREEN_CAPTURE_ENABLED);
  }
}
