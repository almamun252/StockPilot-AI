import { useEffect, useState } from "react";
import { useSession } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import { Button } from "@/components/ui/button";
import { native } from "./shared";
export function NativeStartup() {
  const { loading, error, restore } = useSession(),
    { t } = useLocale(),
    [visible, setVisible] = useState(false),
    [stage, setStage] = useState("PREPARING");
  useEffect(() => {
    const back = (event: Event) => {
      if (event.defaultPrevented) return;
      const dialog = document.querySelector(
        '[role="dialog"][data-state="open"]',
      );
      if (dialog) {
        event.preventDefault();
        document.dispatchEvent(
          new KeyboardEvent("keydown", { key: "Escape", bubbles: true }),
        );
        return;
      }
      const close =
        document.querySelector(".sidebar.mobile-open") &&
        document.querySelector<HTMLButtonElement>(".sidebar-backdrop");
      if (close) {
        event.preventDefault();
        close.click();
      }
    };
    window.addEventListener("stockpilot:back", back);
    return () => window.removeEventListener("stockpilot:back", back);
  }, []);
  useEffect(() => {
    if (!native || !loading) {
      setVisible(false);
      return;
    }
    const timer = setTimeout(() => setVisible(true), 450);
    const poll = setInterval(() => {
      const bridge = (
        window as unknown as {
          Capacitor: {
            nativePromise: (
              p: string,
              m: string,
              a: unknown,
            ) => Promise<{ stage: string }>;
          };
        }
      ).Capacitor;
      void bridge
        .nativePromise("StockPilot", "initialization", {})
        .then((value) => setStage(value.stage))
        .catch(() => {});
    }, 500);
    return () => {
      clearTimeout(timer);
      clearInterval(poll);
    };
  }, [loading]);
  if (!native || (!visible && !error)) return null;
  return (
    <section className="v4-startup" role="status" aria-live="polite">
      <span className="brand-mark">🌱</span>
      <h1>StockPilot AI</h1>
      <p>
        {t(
          error
            ? "Setup could not finish. Your existing data has been kept."
            : (
                {
                  DATABASE: "Creating the local database.",
                  DEMO: "Preparing demonstration data.",
                  MARKET_DATA:"Preparing indexed market history.",
                  READY: "Almost ready.",
                } as Record<string, string>
              )[stage] || "Preparing your application.",
        )}
      </p>
      {error ? (
        <Button onClick={() => void restore()}>{t("Retry")}</Button>
      ) : (
        <span className="v4-spinner" aria-label={t("Loading")} />
      )}
    </section>
  );
}
