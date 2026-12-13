package com.almamun252.stockpilotai;

import com.getcapacitor.*;
import bd.edu.diu.stockpilot.service.InputProblem;
import bd.edu.diu.stockpilot.advisor.ProviderFailure;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.ActivityCallback;
import androidx.activity.result.ActivityResult;
import android.app.Activity;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import java.util.Locale;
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

  private int providerStatus(String code) {
    return switch (code) {
      case "AI_DISCOVERY_LIMITED","PROVIDER_RATE_LIMITED","RATE_LIMITED" -> 429;
      case "PROVIDER_NETWORK_FAILURE","PROVIDER_TIMEOUT","PROVIDER_UNAVAILABLE","CREDENTIAL_STORAGE_UNAVAILABLE","INVALID_RESPONSE" -> 503;
      default -> 400;
    };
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
                      // Demo diagnostics contain exception types only, never SQL, input or secrets.
                      if (BuildConfig.DEBUG && !(error instanceof NativeFailure) && !(error instanceof InputProblem) && !(error instanceof ProviderFailure)) {
                        StringBuilder types = new StringBuilder();
                        Throwable cause = error;
                        for (int depth = 0; cause != null && depth < 6; depth++) {
                          if (depth > 0) types.append(" -> ");
                          types.append(cause.getClass().getSimpleName());
                          cause = cause.getCause();
                        }
                        android.util.Log.e("StockPilot", "Local operation failed: " + types);
                      }
                      int status =
                          error instanceof NativeFailure failure
                              ? failure.status
                              : error instanceof ProviderFailure provider
                                  ? providerStatus(provider.getStatus())
                              : error instanceof InputProblem issue && issue.code().equals("CHAT_NOT_FOUND") ? 404
                              : error instanceof InputProblem issue && issue.code().equals("CHAT_CONTEXT_FAILED") ? 503
                              : error instanceof IllegalArgumentException
                                      || error instanceof JSONException
                                  ? 400
                                  : error
                                          instanceof
                                          android.database.sqlite.SQLiteConstraintException
                                      ? 409
                                      : error instanceof bd.edu.diu.stockpilot.domain.exception.StockPilotException ? 409 : 500;
                      stage = status == 500 ? "FAILED" : "READY";
                      JSObject response = new JSObject();
                      response.put("status", status);
                      JSObject problem = new JSObject();
                      if (error instanceof InputProblem input) {
                        problem.put("code", input.code());
                        problem.put("fieldErrors", new JSONObject(input.fields()));
                      } else if (error instanceof ProviderFailure failure) {
                        problem.put("code",failure.getStatus());
                      } else {
                        problem.put("code", InputProblem.legacyCode(error.getMessage(), "NATIVE_" + status));
                      }
                      problem.put(
                          "message",
                          error instanceof NativeFailure
                              ? "Review the operation details"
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

  private TextToSpeech speaker;
  private boolean speechReady;

  @PluginMethod
  public void dictate(PluginCall call) {
    getActivity().runOnUiThread(() -> {
      String language="bn".equals(call.getString("language"))?"bn-BD":"en-BD";
      Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE,language)
          .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
      try { startActivityForResult(call,intent,"receiveDictation"); }
      catch (android.content.ActivityNotFoundException failure) { call.reject("VOICE_UNAVAILABLE"); }
    });
  }

  @ActivityCallback
  private void receiveDictation(PluginCall call,ActivityResult result) {
    if (call==null) return;
    var intent=result.getData();
    var values=intent==null?null:intent.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
    JSObject response=new JSObject();
    response.put("text",result.getResultCode()==Activity.RESULT_OK && values!=null && !values.isEmpty()?values.get(0):"");
    call.resolve(response);
  }

  @PluginMethod
  public void readAnswer(PluginCall call) {
    getActivity().runOnUiThread(() -> {
      if(speaker==null) {
        speaker=new TextToSpeech(getContext(),status->getActivity().runOnUiThread(()->{
          speechReady=status==TextToSpeech.SUCCESS;
          speak(call);
        }));
      } else speak(call);
    });
  }

  private void speak(PluginCall call) {
    if (!speechReady || speaker==null) {call.reject("VOICE_UNAVAILABLE");return;}
    String text=call.getString("text","");
    int language=speaker.setLanguage(Locale.forLanguageTag("bn".equals(call.getString("language"))?"bn-BD":"en-BD"));
    if(text.isBlank()||text.length()>2500||language<0 || speaker.speak(text,TextToSpeech.QUEUE_FLUSH,null,"product-answer")==TextToSpeech.ERROR) {
      call.reject("VOICE_UNAVAILABLE");return;
    }
    call.resolve();
  }

  @PluginMethod
  public void stopSpeech(PluginCall call) {
    getActivity().runOnUiThread(()->{
      if(speaker!=null)speaker.stop();
      call.resolve();
    });
  }

  @Override
  protected void handleOnDestroy() {
    if(speaker!=null)speaker.shutdown();
    worker.shutdown();
    super.handleOnDestroy();
  }
}
