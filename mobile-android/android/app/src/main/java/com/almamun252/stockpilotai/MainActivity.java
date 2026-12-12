package com.almamun252.stockpilotai;

import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.WebSettings;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.*;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
  @Override
  public void onCreate(Bundle state) {
    registerPlugin(StockPilotPlugin.class);
    super.onCreate(state);
    getWindow()
        .setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
    getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    WebSettings settings = bridge.getWebView().getSettings();
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    android.webkit.WebView.setWebContentsDebuggingEnabled(false);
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
}
