import { useRef, useState } from "react";
import { ExternalLink, Eye, EyeOff } from "lucide-react";
import { useQueryClient } from "@tanstack/react-query";
import { ApiError, api } from "@/api/client";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { Card, Loading, PageHeading } from "@/components/common";
import { Button } from "@/components/ui/button";
import { Modal } from "@/components/ui/dialog";
import { date } from "@/utils/format";
import { geminiErrors } from "@/i18n/gemini";
import "./gemini.css";

type Mode = "AUTOMATIC" | "MANUAL";
type Model = { id: string; displayName: string; capabilities: string[] };
type Discovery = { models: Model[]; automaticModel: string };
type Settings = {
  configured: boolean;
  mode: Mode;
  model: string;
  maskedKey?: string;
  lastStatus: string;
  lastSuccessfulTestAt?: string;
  personalEnabled: boolean;
};
type Tested = { connectionResult: string; testedModel: string };
const path = "/me/ai-settings";

function errorCode(error: unknown) {
  return error instanceof ApiError ? error.problem.code : "AI_SETTINGS_FAILED";
}

export function AISettingsPage() {
  const { t } = useLocale();
  const settings = useApi<Settings>(path);
  const client = useQueryClient();
  const saved = settings.data;
  const [key, setKey] = useState("");
  const [visible, setVisible] = useState(false);
  const [draftMode, setMode] = useState<Mode>();
  const [draftModel, setModel] = useState<string>();
  const [discovery, setDiscovery] = useState<Discovery>();
  const [test, setTest] = useState<Tested>();
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [remove, setRemove] = useState(false);
  const [busy, setBusy] = useState("");
  const lock = useRef(false);

  const mode = draftMode ?? saved?.mode ?? "AUTOMATIC";
  const rememberedModel = key === "" ? saved?.model || "" : "";
  const manual = draftModel ?? rememberedModel;
  const model = mode === "AUTOMATIC" ? discovery?.automaticModel ?? rememberedModel : manual;
  const canUseKey = key.length > 0 || !!saved?.configured;
  const oldModel = !!manual && !discovery?.models.some(item => item.id === manual);
  const manualUnavailable = mode === "MANUAL" && !!discovery && (!manual || oldModel);
  const changed = key !== "" || mode !== saved?.mode || model !== saved?.model;
  const connectionStatus = test?.connectionResult || (!changed ? saved?.lastStatus : "");
  const hasAttention = !!connectionStatus && !["NOT_CONFIGURED", "NOT_TESTED", "CONFIGURED_NOT_VERIFIED", "CONNECTED"].includes(connectionStatus);

  function changeKey(value: string) {
    setKey(value);
    setDiscovery(undefined);
    setModel(undefined);
    clearFeedback();
  }

  function clearFeedback() {
    setError("");
    setNotice("");
    setTest(undefined);
  }

  async function action(kind: "discover" | "refresh" | "test" | "save" | "remove") {
    if (lock.current) return;
    lock.current = true;
    setBusy(kind);
    setError("");
    setNotice("");
    const credential = key === "" ? {} : { apiKey: key };
    try {
      if (kind === "discover" || kind === "refresh") {
        const found = await api<Discovery>(path + "/models", {
          method: "POST", body: { ...credential, refresh: kind === "refresh" },
        });
        setDiscovery(found);
        setTest(undefined);
      } else if (kind === "test") {
        setTest(undefined);
        const tested = await api<Tested>(path + "/test", {
          method: "POST", body: { ...credential, mode, model },
        });
        setTest(tested);
        if (!changed) await client.invalidateQueries({ queryKey: ["api", path] });
      } else {
        const result = kind === "save"
          ? await api<Settings>(path, { method: "PUT", body: { ...credential, mode, model } })
          : await api<Settings>(path, { method: "DELETE" });
        client.setQueryData(["api", path], result);
        setKey("");
        setVisible(false);
        setMode(undefined);
        setModel(undefined);
        setRemove(false);
        if (kind === "remove") {
          setDiscovery(undefined);
          setTest(undefined);
        }
        setNotice(kind === "save" ? "Credential saved securely." : "Configuration removed");
        await client.invalidateQueries({ queryKey: ["api"] });
      }
    } catch (failure) {
      setError(errorCode(failure));
    } finally {
      lock.current = false;
      setBusy("");
    }
  }

  return <>
    <PageHeading title="AI Configuration" description="Connect your personal Gemini key and choose a model for Smart Advice." />
    {settings.isLoading ? <Loading /> : <div className="two-col">
      <Card title="Google Gemini">
        <form className="gemini-settings" onSubmit={event => { event.preventDefault(); void action("save"); }}>
          <fieldset disabled={!!busy}>
            <legend>{t("1. API key")}</legend>
            {saved?.configured && <p>{t("Saved key")} {saved.maskedKey}</p>}
            <label>{t(saved?.configured ? "Replace API Key" : "Gemini API key")}
              <div className="secret-input">
                <input name="geminiApiKey" type={visible ? "text" : "password"} value={key}
                  onChange={event => changeKey(event.target.value)} autoComplete="off" spellCheck={false} />
                <button type="button" className="icon-button" aria-label={t(visible ? "Hide API key" : "Show API key")}
                  aria-pressed={visible} onClick={() => setVisible(!visible)}>
                  {visible ? <EyeOff size={17} /> : <Eye size={17} />}
                </button>
              </div>
            </label>
            <p className="muted">{t("Your key is encrypted when saved. Leave the field blank to keep your saved key.")}</p>
            <a className="text-link" href="https://aistudio.google.com/apikey" target="_blank" rel="noopener noreferrer">
              {t("Create a key in Google AI Studio")} <ExternalLink size={14} />
            </a>
          </fieldset>

          <fieldset disabled={!!busy || !canUseKey || saved?.personalEnabled === false}>
            <legend>{t("2. Discover models")}</legend>
            <div className="actions">
              <Button type="button" onClick={() => void action("discover")}>{t("Discover Available Models")}</Button>
              <Button type="button" variant="secondary" onClick={() => void action("refresh")}>{t("Refresh Models")}</Button>
            </div>
            {discovery && <p role="status">{t(discovery.models.length ? "Model discovery successful." : "Google returned no supported text models.")}</p>}
          </fieldset>

          <fieldset disabled={!!busy}>
            <legend>{t("3. Select a model")}</legend>
            <label>{t("Selection mode")}
              <select value={mode} onChange={event => { setMode(event.target.value as Mode); clearFeedback(); }}>
                <option value="AUTOMATIC">{t("Automatic — Recommended")}</option>
                <option value="MANUAL">{t("Manual")}</option>
              </select>
            </label>
            {mode === "MANUAL" ? <label>{t("Model")}
              <select value={manual} onChange={event => { setModel(event.target.value); clearFeedback(); }}>
                <option value="">{t("Choose a discovered model")}</option>
                {oldModel && <option value={manual} disabled={!!discovery}>{manual} · {t(discovery ? "Unavailable" : "Saved selection")}</option>}
                {discovery?.models.map(item => <option value={item.id} key={item.id}>{item.displayName} ({item.id})</option>)}
              </select>
            </label> : <p>{model || t(discovery ? "No efficient automatic candidate was found. Choose a model manually." : "Discover models to complete automatic selection.")}</p>}
            {model && discovery?.models.some(item => item.id === model) &&
              <p className="muted">{t("Text generation listed by Google. Test Connection checks access for this key.")}</p>}
            {manualUnavailable && <p className="notice">{t("Choose another discovered model.")}</p>}
          </fieldset>

          <fieldset disabled={!!busy || !canUseKey || !model || manualUnavailable || saved?.personalEnabled === false}>
            <legend>{t("4. Test connection")}</legend>
            <p className="muted">{t("Testing sends a short sample and may use a small amount of API quota.")}</p>
            <Button type="button" variant="secondary" onClick={() => void action("test")}>{t("Test Connection")}</Button>
          </fieldset>

          <fieldset disabled={!!busy}>
            <legend>{t("5. Save configuration")}</legend>
            <div className="actions">
              <Button type="submit" disabled={!canUseKey || (mode === "MANUAL" && (!model || manualUnavailable))}>{t("Save Configuration")}</Button>
              <Button type="button" variant="destructive" disabled={!saved?.configured} onClick={() => setRemove(true)}>{t("Remove API Key")}</Button>
            </div>
          </fieldset>
          {busy && <p role="status">{t("Processing…")}</p>}
        </form>
      </Card>
      <Card title="Connection status">
        {notice && <p role="status">{t(notice)}</p>}
        {saved?.configured && !notice && <p>{t("Credential saved securely.")}</p>}
        {saved?.personalEnabled === false && <p className="notice">{t(geminiErrors.DISABLED)}</p>}
        {connectionStatus === "CONNECTED"
          ? <p role="status">{t("Generation connection verified.")} {test?.testedModel || saved?.model}</p>
          : <p>{t(hasAttention ? "Configuration requires attention." : "Connection has not been verified.")}</p>}
        {!test && !changed && saved?.lastSuccessfulTestAt && <p>{t("Last successful test")} {date(saved.lastSuccessfulTestAt)}</p>}
        {(error || settings.error || hasAttention) && <p className="error-panel" role="alert">
          {t(geminiErrors[error || (settings.error ? errorCode(settings.error) : connectionStatus || "")] || geminiErrors.AI_SETTINGS_FAILED)}
        </p>}
      </Card>
    </div>}
    <Modal open={remove} onOpenChange={value => { if (!busy) setRemove(value); }} title={t("Remove API Key")}
      description={t("Remove your saved personal credential. Existing recommendations stay in history; local fallback remains available.")}>
      <Button variant="destructive" disabled={!!busy} onClick={() => void action("remove")}>{t("Confirm removal")}</Button>
    </Modal>
  </>;
}
