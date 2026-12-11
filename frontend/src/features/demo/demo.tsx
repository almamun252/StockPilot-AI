import { useLocale } from "@/i18n/provider";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ShieldCheck,
  Warehouse,
  ClipboardCheck,
  Leaf,
  ShoppingBasket,
} from "lucide-react";
import { useApi } from "@/hooks/data";
import { useSession } from "@/features/auth/session";
import { Button } from "@/components/ui/button";
import { ErrorPanel } from "@/components/common";
type Scenario = {
  batchId: string;
  ownerEmail: string;
  productId: string;
  marketId: string;
  forecastId: string;
};
export function useDemo() {
  return useApi<{
    enabled: boolean;
    password?: string;
    emails?: string[];
    stale?: boolean;
    initializedOn?: string;
    scenarios?: Scenario[];
  }>("/demo/status");
}
export function DemoIndicator() {
  const { t } = useLocale();
  const demo = useDemo();
  return demo.data?.enabled ? (
    <aside className="demo-banner">
      <strong>{t("DEMO MODE · SYNTHETIC DATA")}</strong>
      <span>
        {demo.data.stale
          ? "Dataset dated " +
            demo.data.initializedOn +
            " — reset explicitly for fresh market/quality scenarios."
          : t(
              "Local university demonstration. Prices and transactions are invented.",
            )}
      </span>
    </aside>
  ) : null;
}
export function QuickDemoAccess() {
  const { t } = useLocale();
  const demo = useDemo();
  const { login } = useSession();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  const roles = [
    ["Administrator", "Accounts and warehouse configuration", ShieldCheck],
    ["Warehouse Manager", "Approvals, billing and payments", Warehouse],
    ["Warehouse Staff", "Inspections, deposits and releases", ClipboardCheck],
    ["Farmer", "Owned harvest, sales and market advice", Leaf],
    ["Trader", "Supplier lots, storage and sales", ShoppingBasket],
  ] as const;
  if (!demo.data?.enabled) return null;
  async function enter(email: string) {
    setBusy(true);
    setError(undefined);
    try {
      await login(email, demo.data!.password!);
      navigate("/", { replace: true });
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="quick-demo">
      <h2>{t("Quick Demo Access")}</h2>
      <p>
        {t("Real accounts and secure sessions · Demo-only password:")}{" "}
        <code>{demo.data.password}</code>
      </p>
      <div className="demo-accounts">
        {roles.map(([name, description, Icon], index) => (
          <Button
            key={name}
            type="button"
            variant="secondary"
            className="demo-account"
            disabled={busy}
            onClick={() => void enter(demo.data!.emails![index])}
          >
            <Icon size={21} />
            <span>
              <strong>{t(name)}</strong>
              <small>{t(description)}</small>
            </span>
          </Button>
        ))}
      </div>
      <ErrorPanel error={error} />
    </section>
  );
}
