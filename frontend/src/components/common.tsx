import { FriendlyReference, kindFor, receipt } from "./lookup";
import { useState, type ReactNode } from "react";
import { Link } from "react-router-dom";
import {
  AlertCircle,
  ArrowUpRight,
  Inbox,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import { ApiError, rows } from "@/api/client";
import { label, date, short, amount } from "@/utils/format";
import { useLocale } from "@/i18n/provider";
import { Button } from "./ui/button";
import type { Entity, Page } from "@/types/api";
export function PageHeading({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: ReactNode;
}) {
  const { t } = useLocale();
  return (
    <div className="page-heading">
      <div>
        <div className="eyebrow">STOCKPILOT / WORKSPACE</div>
        <h1>{t(title)}</h1>
        <p>{t(description)}</p>
      </div>
      {action}
    </div>
  );
}
export function Card({
  title,
  children,
  aside,
  className = "",
}: {
  title?: string;
  children: ReactNode;
  aside?: ReactNode;
  className?: string;
}) {
  const { t } = useLocale();
  return (
    <section className={`card ${className}`}>
      {title && (
        <header className="card-heading">
          <h2>{t(title)}</h2>
          {aside}
        </header>
      )}
      {children}
    </section>
  );
}
export function Badge({ value }: { value: unknown }) {
  const { t } = useLocale();
  const s = String(value ?? "Unavailable");
  return (
    <span
      className={`badge ${["ACTIVE", "GOOD", "PAID", "APPROVED", "PROVIDER_OK", "LOW"].includes(s) ? "positive" : /SPOILED|HIGH|REJECTED|SUSPENDED|FAILED|STALE/.test(s) ? "negative" : "neutral"}`}
    >
      {t(s)}
    </span>
  );
}
export function Empty({
  text = "No records yet",
  description = "Available records will appear here. No sample records are created.",
}: {
  text?: string;
  description?: string;
}) {
  const { t } = useLocale();
  return (
    <div className="empty">
      <Inbox size={28} />
      <strong>{t(text)}</strong>
      <p>{t(description)}</p>
    </div>
  );
}
export function Loading() {
  return (
    <div className="skeleton-stack" aria-label="Loading" aria-busy="true">
      <div />
      <div />
      <div />
    </div>
  );
}
export function ErrorPanel({
  error,
  retry,
}: {
  error: unknown;
  retry?: () => void;
}) {
  const { t } = useLocale();
  if (!error) return null;
  const e = error as Error;
  const api = error instanceof ApiError ? error : null;
  return (
    <div className="error-panel" role="alert">
      <AlertCircle size={18} />
      <div>
        <strong>
          {t(
            api?.status === 403
              ? "Access restricted"
              : api?.status === 412
                ? "Inventory changed — refresh before releasing"
                : api?.status === 429
                  ? "Request limit reached"
                  : api?.status === 401
                    ? "Your session needs attention"
                    : "Unable to complete request",
          )}
        </strong>
        <p>{t(e.message)}</p>
        {api?.problem.fieldErrors && (
          <ul>
            {Object.entries(api.problem.fieldErrors).map(([k, v]) => (
              <li key={k}>
                {t(label(k))}: {t(v)}
              </li>
            ))}
          </ul>
        )}
        {api?.problem.correlationId && (
          <small>Reference: {api.problem.correlationId}</small>
        )}
        {retry && (
          <Button variant="ghost" onClick={retry}>
            <RefreshCw size={14} />
            Retry
          </Button>
        )}
      </div>
    </div>
  );
}
export function Stat({
  title,
  value,
  note,
  icon,
}: {
  title: string;
  value: unknown;
  note: string;
  icon?: ReactNode;
}) {
  const { t } = useLocale();
  return (
    <div className="stat card">
      <div className="stat-label">
        {t(title)}
        {icon}
      </div>
      <strong>
        {value === null || value === undefined
          ? t("Unavailable")
          : value === "Unavailable"
            ? t("Unavailable")
            : String(value)}
      </strong>
      <small>{note}</small>
    </div>
  );
}
export function ValueView({
  value,
  name = "",
}: {
  value: unknown;
  name?: string;
}) {
  const { t } = useLocale();
  if (value === null || value === undefined)
    return <span className="muted">{t("Unavailable")}</span>;
  if (typeof value === "boolean") return <span>{t(value ? "Yes" : "No")}</span>;
  if (typeof value === "object") {
    if (Array.isArray(value))
      return (
        <div className="value-list">
          {value.length ? (
            value.map((v, i) => <ValueView key={i} value={v} />)
          ) : (
            <span className="muted">{t("None recorded")}</span>
          )}
        </div>
      );
    return <Details data={value as Entity} />;
  }
  if (
    /status|condition|provenance|action|origin|level|paymentState|storageType|storageContext|costCompleteness/.test(
      name,
    )
  )
    return <Badge value={value} />;
  if (
    typeof value === "string" &&
    /^[a-f0-9]{8}-[a-f0-9-]{27}$/i.test(value) &&
    !kindFor(name)
  )
    return <span>{receipt(value)}</span>;
  if (
    typeof value === "string" &&
    /^[a-f0-9]{8}-[a-f0-9-]{27}$/i.test(value) &&
    kindFor(name)
  )
    return <FriendlyReference kind={kindFor(name)} value={value} />;
  if (/Id$|_id$/.test(name))
    return <FriendlyReference kind={kindFor(name)} value={value} />;
  if (/BdtPerKg$|_bdt_per_kg$/.test(name))
    return <span>{amount(value)} / kg</span>;
  if (/(Bdt|_bdt)$/.test(name)) return <span>{amount(value)}</span>;
  if (/Kg$|_kg$/.test(name)) return <span>{amount(value, "kg")}</span>;
  if (/At$|_at$|On$|_on$|Date$|_date$/.test(name))
    return <span>{date(value)}</span>;
  return (
    <span className={/id$|Id$/.test(name) ? "mono" : ""}>
      {String(value)}
      {/(Bdt|_bdt)$/.test(name) ? " BDT" : /Kg$|_kg$/.test(name) ? " kg" : ""}
    </span>
  );
}
export function Details({
  data,
  omit = [],
}: {
  data: Entity;
  omit?: string[];
}) {
  const { t } = useLocale();
  return (
    <dl className="details">
      {Object.entries(data)
        .filter(([k]) => !omit.includes(k) && k !== "id")
        .map(([k, v]) => (
          <div key={k}>
            <dt>{t(label(k))}</dt>
            <dd>
              <ValueView name={k} value={v} />
            </dd>
          </div>
        ))}
    </dl>
  );
}
export interface Column {
  key: string;
  title?: string;
  render?: (r: Entity) => ReactNode;
}
export function DataTable({
  data,
  columns,
  onSelect,
}: {
  data: Entity[];
  columns: Column[];
  onSelect?: (r: Entity) => void;
}) {
  const { t } = useLocale();
  const [sort, setSort] = useState<{ key: string; desc: boolean } | null>(null);
  const list = [...data];
  if (sort)
    list.sort(
      (a, b) =>
        String(a[sort.key] ?? "").localeCompare(
          String(b[sort.key] ?? ""),
          undefined,
          { numeric: true },
        ) * (sort.desc ? -1 : 1),
    );
  if (!data.length) return <Empty />;
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            {columns.map((c) => (
              <th key={c.key}>
                <button
                  type="button"
                  onClick={() =>
                    setSort({
                      key: c.key,
                      desc: sort?.key === c.key ? !sort.desc : false,
                    })
                  }
                >
                  {t(c.title || (c.key === "id" ? "Reference" : label(c.key)))}
                  {sort?.key === c.key ? (sort.desc ? " ↓" : " ↑") : ""}
                </button>
              </th>
            ))}
            {onSelect && <th>Details</th>}
          </tr>
        </thead>
        <tbody>
          {list.map((r, i) => (
            <tr key={String(r.id || i)}>
              {columns.map((c) => (
                <td key={c.key} data-label={t(c.title || label(c.key))}>
                  {c.render ? (
                    c.render(r)
                  ) : /id$|Id$/.test(c.key) ? (
                    c.key === "id" ? (
                      <span>
                        {String(
                          r.name || r.code || r.displayName || receipt(r.id),
                        )}
                      </span>
                    ) : (
                      <FriendlyReference
                        value={r[c.key]}
                        kind={kindFor(c.key)}
                      />
                    )
                  ) : (
                    <ValueView name={c.key} value={r[c.key]} />
                  )}
                </td>
              ))}
              {onSelect && (
                <td>
                  <button
                    className="table-action"
                    onClick={() => onSelect(r)}
                    aria-label={`View Details ${String(r.name || r.code || receipt(r.id))}`}
                  >
                    <ArrowUpRight size={17} />
                  </button>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
export function Pager({
  page,
  onPage,
  data,
  size = 20,
}: {
  page: number;
  onPage: (n: number) => void;
  data: Page<Entity> | Entity[] | undefined;
  size?: number;
}) {
  const { t } = useLocale();
  const n = rows(data).length;
  const next = Array.isArray(data)
    ? n === size
    : !!data && (page + 1) * size < data.total;
  return (
    <div className="pager">
      <span>
        {Array.isArray(data)
          ? `Page ${page + 1} · ${n} records`
          : `${data?.total ?? "—"} records · Page ${page + 1}`}
      </span>
      <div>
        <Button
          variant="secondary"
          disabled={!page}
          onClick={() => onPage(page - 1)}
        >
          <ChevronLeft size={15} />
          {t("Previous")}
        </Button>
        <Button
          variant="secondary"
          disabled={!next}
          onClick={() => onPage(page + 1)}
        >
          {t("Next")}
          <ChevronRight size={15} />
        </Button>
      </div>
    </div>
  );
}
export function ResourceLink({
  to,
  children,
}: {
  to: string;
  children: ReactNode;
}) {
  return (
    <Link className="text-link" to={to}>
      {children}
      <ArrowUpRight size={14} />
    </Link>
  );
}
