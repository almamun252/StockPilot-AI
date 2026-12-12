package com.almamun252.stockpilotai;

import com.getcapacitor.*;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.concurrent.*;
import org.json.*;

/** Only the bundled, trusted origin can reach the typed Java use cases. */
@CapacitorPlugin(name = "StockPilot")
public class StockPilotPlugin extends Plugin {
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private LocalApi api;
  private volatile String stage = "PREPARING";

  @PluginMethod
  public void initialization(PluginCall call) {
    JSObject result = new JSObject();
    result.put("stage", stage);
    call.resolve(result);
  }

  @PluginMethod
  public void request(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              String origin = getBridge().getWebView().getUrl();
              if (origin == null
                  || !origin.startsWith("https://localhost/")
                      && !origin.equals("https://localhost")) {
                call.reject("Untrusted application origin");
                return;
              }
              worker.execute(
                  () -> {
                    try {
                      if (api == null) {
                        api = new LocalApi(getContext());
                        api.store.progress = value -> stage = value;
                      }
                      Object result =
                          api.request(
                              call.getString("method", "GET"),
                              call.getString("path", ""),
                              call.getObject("body", new JSObject()),
                              call.getString("key", ""),
                              call.getLong("version", -1L));
                      JSObject response = new JSObject();
                      stage = "READY";
                      response.put("status", 200);
                      response.put("data", result);
                      call.resolve(response);
                    } catch (Exception error) {
                      int status =
                          error instanceof NativeFailure failure
                              ? failure.status
                              : error instanceof IllegalArgumentException
                                      || error instanceof JSONException
                                  ? 400
                                  : error
                                          instanceof
                                          android.database.sqlite.SQLiteConstraintException
                                      ? 409
                                      : 500;
                      stage = status == 500 ? "FAILED" : "READY";
                      JSObject response = new JSObject();
                      response.put("status", status);
                      JSObject problem = new JSObject();
                      problem.put("code", "NATIVE_" + status);
                      problem.put(
                          "message",
                          error instanceof NativeFailure
                              ? error.getMessage()
                              : status == 400
                                  ? "Check the supplied fields"
                                  : status == 409
                                      ? "The operation conflicts with retained records"
                                      : "Local operation failed; no partial change was accepted");
                      response.put("data", problem);
                      call.resolve(response);
                    }
                  });
            });
  }

  @Override
  protected void handleOnDestroy() {
    worker.shutdown();
    super.handleOnDestroy();
  }
}
