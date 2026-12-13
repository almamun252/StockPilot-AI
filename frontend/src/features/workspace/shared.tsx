import { useRef, useState, Suspense, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { ArrowUpRight, ChevronDown, Check } from "lucide-react";
import { useQueryClient } from "@tanstack/react-query";
import { api, ApiError } from "@/api/client";
import { useLocale } from "@/i18n/provider";
import { Button } from "@/components/ui/button";
export function Advanced({
  title = "Advanced tools",
  children,
}: {
  title?: string;
  children: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  const { t } = useLocale();
  return (
    <details
      className="advanced-tools"
      open={open}
      onToggle={(e) => setOpen(e.currentTarget.open)}
    >
      <summary>
        {t(title)}
        <ChevronDown size={18} />
      </summary>
      {open && (
        <div className="advanced-body">
          <Suspense fallback={<p>{t("Loading…")}</p>}>{children}</Suspense>
        </div>
      )}
    </details>
  );
}
export function ActionCard({
  to,
  title,
  description,
  icon,
}: {
  to: string;
  title: string;
  description: string;
  icon: ReactNode;
}) {
  const { t } = useLocale();
  return (
    <Link to={to} className="goal-card">
      <span className="goal-icon">{icon}</span>
      <span>
        <strong>{t(title)}</strong>
        <small>{t(description)}</small>
      </span>
      <ArrowUpRight size={19} />
    </Link>
  );
}
export function Steps({
  labels,
  current,
}: {
  labels: string[];
  current: number;
}) {
  const { t } = useLocale();
  return (
    <ol className="workflow-steps">
      {labels.map((label, index) => (
        <li
          key={label}
          className={
            index === current ? "current" : index < current ? "done" : ""
          }
          aria-current={index === current ? "step" : undefined}
        >
          <span>{index < current ? <Check size={15} /> : index + 1}</span>
          <strong>{t(label)}</strong>
        </li>
      ))}
    </ol>
  );
}
export function useCommand() {
  const lock = useRef(false);
  const ticket = useRef({ fingerprint: "", key: "" });
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();
  const client = useQueryClient();
  return {
    pending,
    error,
    clearError: () => setError(undefined),
    run: async <T,>(path: string, body: unknown): Promise<T | undefined> => {
      if (lock.current) return;
      lock.current = true;
      setPending(true);
      setError(undefined);
      const fingerprint = JSON.stringify({ path, body });
      if (ticket.current.fingerprint !== fingerprint)
        ticket.current = { fingerprint, key: crypto.randomUUID() };
      try {
        const result = await api<T>(path, {
          method: "POST",
          body,
          key: ticket.current.key,
        });
        await client.invalidateQueries({ queryKey: ["api"] });
        ticket.current = { fingerprint: "", key: "" };
        return result;
      } catch (e) {
        setError(e);
        if (e instanceof ApiError && e.status > 0 && e.status < 500)
          ticket.current = { fingerprint: "", key: "" };
        return undefined;
      } finally {
        lock.current = false;
        setPending(false);
      }
    },
  };
}
export function TextLink({
  to,
  children,
}: {
  to: string;
  children: ReactNode;
}) {
  return (
    <Button asChild variant="secondary">
      <Link to={to}>
        {children}
        <ArrowUpRight size={15} />
      </Link>
    </Button>
  );
}
