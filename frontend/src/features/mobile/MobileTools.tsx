import { useState } from "react";
import { NavLink } from "react-router-dom";
import {
  Home,
  Boxes,
  ChartNoAxesCombined,
  Menu,
  ClipboardList,
  Warehouse,
  Receipt,
} from "lucide-react";
import * as Dialog from "@radix-ui/react-dialog";
import { useSession, customer, operational } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import { api } from "@/api/client";
import { Button } from "@/components/ui/button";
import { ErrorPanel } from "@/components/common";
import "./mobile.css";
export function MobileTools({ onMenu }: { onMenu: () => void }) {
  const { user, logout } = useSession();
  const { language } = useLocale();
  const bn = language === "bn";
  const [open, setOpen] = useState(false),
    [confirmation, setConfirmation] = useState(""),
    [busy, setBusy] = useState(false),
    [error, setError] = useState<unknown>();
  const links = ["MARKET_REPRESENTATIVE", "MARKET_ADMIN"].includes(
    user?.role || "",
  )
    ? ([
        ["/", bn ? "হোম" : "Home", Home],
        [
          user?.role === "MARKET_ADMIN" ? "/markets/manage" : "/my-markets",
          bn ? "বাজার" : "Markets",
          Boxes,
        ],
        [
          "/update-prices",
          bn ? "দাম আপডেট" : "Update Prices",
          ChartNoAxesCombined,
        ],
        ["/market-history", bn ? "ইতিহাস" : "History", ClipboardList],
      ] as const)
    : customer(user!.role)
      ? ([
          ["/", bn ? "হোম" : "Home", Home],
          ["/my-products", bn ? "পণ্য" : "Products", Boxes],
          ["/prices", bn ? "বাজারদর" : "Market Prices", ChartNoAxesCombined],
          ["/bills", bn ? "হিসাব" : "Accounts", Receipt],
        ] as const)
      : operational(user!.role) ? ([
          ["/", bn ? "হোম" : "Home", Home],
          ["/warehouse/tasks", bn ? "কাজ" : "Tasks", ClipboardList],
          ["/warehouse/facilities", bn ? "গুদাম" : "Warehouse", Warehouse],
          ...(user!.role === "WAREHOUSE_MANAGER" ? [["/warehouse/accounts", bn ? "হিসাব" : "Accounts", Receipt] as const] : []),
        ] as const) : ([
          ["/", bn ? "হোম" : "Home", Home],
          [
            user!.role === "SYSTEM_ADMIN" ? "/users" : "/requests",
            bn ? "কাজ" : "Tasks",
            ClipboardList,
          ],
          [
            user!.role === "SYSTEM_ADMIN" ? "/warehouses" : "/inventory",
            bn ? "গুদাম" : "Storage",
            Boxes,
          ],
        ] as const);
  return (
    <>
      <nav
        data-native={import.meta.env.VITE_STOCKPILOT_MOBILE === "true"}
        className="native-bottom"
        aria-label={bn ? "প্রধান নেভিগেশন" : "Main navigation"}
      >
        {links.map(([to, label, Icon]) => (
          <NavLink key={to} to={to} end={to === "/"}>
            <Icon size={21} />
            <span>{label}</span>
          </NavLink>
        ))}
        <button onClick={onMenu}>
          <Menu size={21} />
          <span>{bn ? "আরও" : "More"}</span>
        </button>
        {import.meta.env.VITE_STOCKPILOT_MOBILE === "true" &&
          user!.role === "SYSTEM_ADMIN" && (
            <button onClick={() => setOpen(true)}>
              <span>↻</span>
              <span>{bn ? "রিসেট" : "Reset"}</span>
            </button>
          )}
      </nav>
      <Dialog.Root open={open} onOpenChange={setOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="modal-overlay" />
          <Dialog.Content className="modal">
            <Dialog.Title>
              {bn ? "লোকাল ডেমো রিসেট" : "Reset local demo"}
            </Dialog.Title>
            <Dialog.Description>
              {bn
                ? "এই অ্যাপের সব পরিবর্তন ও ব্যক্তিগত API কী মুছে যাবে। ডেস্কটপের ডেটা পরিবর্তন হবে না। নিশ্চিত করতে RESET লিখুন।"
                : "Erase all changes and personal API keys in this Android app. Desktop data is unaffected. Type RESET to confirm."}
            </Dialog.Description>
            <label htmlFor="reset-confirm">RESET</label>
            <input
              id="reset-confirm"
              value={confirmation}
              onChange={(e) => setConfirmation(e.target.value)}
              autoComplete="off"
            />
            <ErrorPanel error={error} />
            <Button
              disabled={busy || confirmation !== "RESET"}
              onClick={async () => {
                setBusy(true);
                try {
                  await api("/mobile/reset", {
                    method: "POST",
                    body: { confirmation },
                  });
                  await logout();
                  setOpen(false);
                } catch (e) {
                  setError(e);
                } finally {
                  setBusy(false);
                }
              }}
            >
              {bn ? "রিসেট করুন" : "Reset demo"}
            </Button>
            <Dialog.Close asChild>
              <Button variant="secondary">{bn ? "বাতিল" : "Cancel"}</Button>
            </Dialog.Close>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </>
  );
}
