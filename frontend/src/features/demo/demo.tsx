import * as Dialog from "@radix-ui/react-dialog";
import { useLocale } from "@/i18n/provider";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ShieldCheck,
  Warehouse,
  ClipboardCheck,
  Leaf,
  ShoppingBasket,
  X,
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
    marketRole?: string;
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
    <span
      className="demo-mode-badge"
      title={
        t(
          "Synthetic demonstration data. Prices and transactions are invented.",
        ) +
        (demo.data.initializedOn ? " · " + demo.data.initializedOn : "") +
        (demo.data.stale
          ? " · " + t("Older dataset: check observation dates.")
          : "")
      }
    >
      {t("Demo Mode")}
    </span>
  ) : null;
}
export function QuickDemoAccess() {
  const { t } = useLocale();
  const demo = useDemo();
  const { login } = useSession();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  const roles = [
    ["Administrator", "Accounts and warehouse configuration", ShieldCheck],
    [
      "Warehouse Owner & Manager",
      "Own products and warehouse operations",
      Warehouse,
    ],
    ["Warehouse Staff", "Inspections, deposits and releases", ClipboardCheck],
    ["Farmer", "Owned harvest, sales and market advice", Leaf],
    ["Trader", "Supplier lots, storage and sales", ShoppingBasket],
    [
      demo.data?.marketRole === "MARKET_ADMIN"
        ? "Market Administrator"
        : "Market Representative",
      "Market Management",
      ShoppingBasket,
    ],
  ] as const;
  if (!demo.data?.enabled) return null;
  async function enter(email: string) {
    setBusy(true);
    setError(undefined);
    try {
      await login(email, demo.data!.password!);
      setOpen(false);
      navigate("/", { replace: true });
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }
  return (
    <Dialog.Root open={open} onOpenChange={setOpen}>
      <Dialog.Trigger asChild>
        <Button
          type="button"
          variant="secondary"
          className="quick-demo-trigger"
        >
          {t("Quick Demo Access")}
        </Button>
      </Dialog.Trigger>
      <Dialog.Portal>
        <Dialog.Overlay className="modal-overlay" />
        <Dialog.Content className="modal demo-dialog" aria-busy={busy}>
          <Dialog.Title className="modal-title">
            {t("Quick Demo Access")}
          </Dialog.Title>
          <Dialog.Description className="muted">
            {t("Choose a role to explore the synthetic university demo.")}
          </Dialog.Description>
          <Dialog.Close
            className="icon-button modal-close"
            aria-label={t("Close")}
          >
            <X size={18} />
          </Dialog.Close>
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
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
