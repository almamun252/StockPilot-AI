import { useRef, useState } from "react";
import { Link } from "react-router-dom";
import { Eye, EyeOff, KeyRound, ExternalLink, ShieldCheck } from "lucide-react";
import { useQueryClient } from "@tanstack/react-query";
import { api } from "@/api/client";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import {
  Card,
  PageHeading,
  Badge,
  ErrorPanel,
  Loading,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { Modal } from "@/components/ui/dialog";
import { date } from "@/utils/format";
import type { Entity } from "@/types/api";
export function AISettingsPage() {
  const { t } = useLocale();
  const q = useApi<Entity>("/me/ai-settings");
  const client = useQueryClient();
  const [key, setKey] = useState("");
  const [visible, setVisible] = useState(false);
  const [busy, setBusy] = useState(false);
  const lock = useRef(false);
  const [error, setError] = useState<unknown>();
  const [message, setMessage] = useState("");
  const [remove, setRemove] = useState(false);
  async function action(kind: "save" | "test" | "remove") {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError(undefined);
    setMessage("");
    try {
      const result = await api<Entity>(
        "/me/ai-settings" + (kind === "test" ? "/test" : ""),
        {
          method:
            kind === "save" ? "PUT" : kind === "remove" ? "DELETE" : "POST",
          body: kind === "save" ? { apiKey: key } : undefined,
        },
      );
      setKey("");
      setVisible(false);
      setRemove(false);
      setMessage(
        kind === "test"
          ? String(result.connectionResult || result.lastStatus)
          : kind === "save"
            ? "Configuration saved"
            : "Configuration removed",
      );
      await client.invalidateQueries({ queryKey: ["api"] });
    } catch (e) {
      setError(e);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  return (
    <>
      <PageHeading
        title="AI Configuration"
        description="Your personal, write-only Gemini credentials. Changes take effect without a restart."
      />
      <div className="two-col">
        <Card title="Google Gemini">
          <div className="actions">
            <KeyRound size={27} />
            <Badge
              value={q.data?.configured ? "Configured" : "Not configured"}
            />
          </div>
          {q.isLoading ? (
            <Loading />
          ) : (
            <>
              <ErrorPanel error={q.error} />
              <dl className="details">
                <div>
                  <dt>{t("Saved key")}</dt>
                  <dd>{String(q.data?.maskedKey || "Not configured")}</dd>
                </div>
                <div>
                  <dt>Model</dt>
                  <dd>{String(q.data?.model || "Unavailable")}</dd>
                </div>
                <div>
                  <dt>{t("Last successful test")}</dt>
                  <dd>{date(q.data?.lastSuccessfulTestAt)}</dd>
                </div>
                <div>
                  <dt>Connection status</dt>
                  <dd>
                    <Badge value={q.data?.lastStatus || "NOT_TESTED"} />
                  </dd>
                </div>
              </dl>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  void action("save");
                }}
              >
                <label>
                  {t(q.data?.configured ? "Replace API Key" : "Gemini API key")}
                  <div className="secret-input">
                    <input
                      name="geminiApiKey"
                      type={visible ? "text" : "password"}
                      value={key}
                      onChange={(e) => setKey(e.target.value)}
                      minLength={16}
                      maxLength={512}
                      required
                      autoComplete="off"
                      spellCheck={false}
                      disabled={busy}
                    />
                    <button
                      type="button"
                      className="icon-button"
                      aria-label={visible ? "Hide API key" : "Show API key"}
                      aria-pressed={visible}
                      onClick={() => setVisible(!visible)}
                    >
                      {visible ? <EyeOff size={17} /> : <Eye size={17} />}
                    </button>
                  </div>
                </label>
                <Button type="submit" disabled={busy || !key}>
                  {t("Save Configuration")}
                </Button>
              </form>
              <div className="actions">
                <Button
                  variant="secondary"
                  onClick={() => void action("test")}
                  disabled={busy || !q.data?.configured}
                >
                  {busy ? "Processing…" : t("Test Connection")}
                </Button>
                <Button
                  variant="destructive"
                  onClick={() => setRemove(true)}
                  disabled={busy || !q.data?.configured}
                >
                  {t("Remove API Key")}
                </Button>
              </div>
              <ErrorPanel error={error} />
              {message && (
                <div
                  className={
                    /PROVIDER_|INVALID_RESPONSE|DISABLED|UNAVAILABLE/.test(
                      message,
                    )
                      ? "error-panel"
                      : "success"
                  }
                  role="status"
                >
                  {t(message)}
                </div>
              )}
              {q.data?.personalEnabled === false && (
                <p className="notice">
                  Personal AI is disabled by the administrator. Local
                  recommendations remain available.
                </p>
              )}
            </>
          )}
        </Card>
        <Card title="Connect securely">
          <ShieldCheck size={28} />
          <ol>
            <li>{t("Create a Gemini key in Google AI Studio.")}</li>
            <li>{t("Paste the key here and save your configuration.")}</li>
            <li>
              {t("Use Test Connection explicitly, then open the AI Advisor.")}
            </li>
          </ol>
          <a
            className="text-link"
            href="https://aistudio.google.com/apikey"
            target="_blank"
            rel="noopener noreferrer"
          >
            Google AI Studio <ExternalLink size={14} />
          </a>
          <p className="notice">
            Saved keys are encrypted by the backend and never returned. The mask
            is not your key. Do not share your key. No browser storage is used
            for credentials.
          </p>
          <p>
            Invalid/revoked key: replace the saved key. Quota/rate limit: wait
            or review your Google AI Studio plan. Timeout/unavailable: retry
            later. Connection tests use a small bounded request and may count
            against provider usage.
          </p>
          <p>
            Without an available key, the advisor uses clearly labeled local
            rules or reports insufficient data. It never automatically sells or
            withdraws stock.
          </p>
          <Link className="text-link" to="/advisor">
            Open AI Advisor →
          </Link>
        </Card>
      </div>
      <Modal
        open={remove}
        onOpenChange={(v) => {
          if (!busy) setRemove(v);
        }}
        title={t("Remove API Key")}
        description="Remove your saved personal credential. Existing recommendations stay in history; local fallback remains available."
      >
        <Button
          variant="destructive"
          disabled={busy}
          onClick={() => void action("remove")}
        >
          {t("Confirm removal")}
        </Button>
      </Modal>
    </>
  );
}
