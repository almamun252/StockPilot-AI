package com.almamun252.stockpilotai;

import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.*;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebViewClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;

public class MainActivity extends BridgeActivity {
  private CaptureProtection captureProtection;
  private String captureGuardScript;

  @Override
  public void onCreate(Bundle state) {
    registerPlugin(StockPilotPlugin.class);
    super.onCreate(state);
    captureProtection = new CaptureProtection(getWindow(), BuildConfig.DEMO_SCREEN_CAPTURE_ENABLED);
    getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    WebSettings settings = bridge.getWebView().getSettings();
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    android.webkit.WebView.setWebContentsDebuggingEnabled(false);
    installDemoCaptureGuard();
    ViewCompat.setOnApplyWindowInsetsListener(
        bridge.getWebView(),
        (view, insets) -> {
          var bars =
              insets.getInsets(
                  WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          var keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
          view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
          return insets;
        });
    getOnBackPressedDispatcher()
        .addCallback(
            this,
            new OnBackPressedCallback(true) {
              @Override
              public void handleOnBackPressed() {
                bridge
                    .getWebView()
                    .evaluateJavascript(
                        "window.dispatchEvent(new"
                            + " CustomEvent('stockpilot:back',{cancelable:true}))",
                        handled -> {
                          if ("false".equals(handled)) return;
                          if (bridge.getWebView().canGoBack()) bridge.getWebView().goBack();
                          else moveTaskToBack(true);
                        });
              }
            });
  }

  private void installDemoCaptureGuard() {
    if (!BuildConfig.DEMO_SCREEN_CAPTURE_ENABLED) return;
    try (var input = getAssets().open("demo-capture-guard.js")) {
      captureGuardScript = new String(input.readAllBytes(), StandardCharsets.UTF_8);
    } catch (java.io.IOException error) {
      // Missing guard leaves FLAG_SECURE enabled; never expose credential entry as a fallback.
      android.util.Log.w("StockPilot", "Capture guard unavailable; capture protection retained");
      return;
    }
    bridge.getWebView().addJavascriptInterface(new DemoCaptureBridge(), "StockPilotCapture");
    bridge.setWebViewClient(
        new BridgeWebViewClient(bridge) {
          @Override
          public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
            captureProtection.protect();
            super.onPageStarted(view, url, icon);
          }

          @Override
          public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            if (CaptureProtection.trusted(url)) view.evaluateJavascript(captureGuardScript, null);
          }

          @Override
          public void doUpdateVisitedHistory(WebView view, String url, boolean reload) {
            captureProtection.protect();
            super.doUpdateVisitedHistory(view, url, reload);
            refreshCaptureGuard();
          }
        });
  }

  private void refreshCaptureGuard() {
    if (captureGuardScript != null
        && bridge != null
        && CaptureProtection.trusted(bridge.getWebView().getUrl())) {
      bridge.getWebView().evaluateJavascript("window.StockPilotCaptureGuard?.refresh()", null);
    }
  }

  @Override
  public void onResume() {
    super.onResume();
    if (captureProtection != null) {
      captureProtection.foreground(true);
      refreshCaptureGuard();
    }
  }

  @Override
  public void onPause() {
    if (captureProtection != null) captureProtection.foreground(false);
    super.onPause();
  }

  /** Demo-only, presence-only bridge; it cannot relax production or protected-route policy. */
  public final class DemoCaptureBridge {
    @JavascriptInterface
    public boolean protect(boolean credentialInputsPresent) {
      CountDownLatch applied = new CountDownLatch(1);
      runOnUiThread(
          () -> {
            try {
              if (isFinishing() || isDestroyed()) captureProtection.protect();
              else captureProtection.update(bridge.getWebView().getUrl(), credentialInputsPresent);
            } finally {
              applied.countDown();
            }
          });
      try {
        // JavaScript waits for the UI-thread window update before it can paint credential controls.
        applied.await();
        return true;
      } catch (InterruptedException error) {
        Thread.currentThread().interrupt();
        runOnUiThread(() -> captureProtection.protect());
        return false;
      }
    }
  }
}
