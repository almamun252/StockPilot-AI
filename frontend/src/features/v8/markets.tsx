import { useLocalizedValidation } from "@/hooks/validation";
import { useState } from "react";
import {
  Link,
  useNavigate,
  useParams,
  useSearchParams,
} from "react-router-dom";
import {
  Bell,
  ChevronRight,
  ClipboardList,
  History,
  MapPin,
  Pencil,
  Plus,
  Store,
  Users,
} from "lucide-react";
import { useLocale } from "@/i18n/provider";
import { useSession } from "@/features/auth/session";
import { useApi } from "@/hooks/data";
import { Button } from "@/components/ui/button";
import { ErrorPanel, Loading, PageHeading } from "@/components/common";
import { useCommand } from "@/features/workspace/shared";
import { displayName } from "@/features/v5/names";
import { date, today } from "@/utils/format";
import type { Entity, Page } from "@/types/api";

export const enabled = (v: unknown) => v !== false && v !== 0 && v !== "0";
export const matches = (item: Entity, search: string) =>
  [
    item.name,
    item.nameEn,
    item.nameBn,
    item.regionEn,
    item.regionBn,
    item.district,
    item.catalogKey,
    ...(Array.isArray(item.aliases) ? item.aliases : []),
  ]
    .join(" ")
    .toLocaleLowerCase()
    .includes(search.trim().toLocaleLowerCase());

export function useMarketWorkspace() {
  const { user } = useSession(),
    { language } = useLocale();
  const admin = ["SYSTEM_ADMIN", "MARKET_ADMIN"].includes(user?.role || "");
  const dashboard = useApi<Entity>("/v5/reporting");
  const catalog = useApi<Page<Entity>>("/v5/catalog/markets?size=100");
  const people = useApi<Page<Entity>>(
    "/users?role=MARKET_REPRESENTATIVE&size=100",
    admin,
  );
  const assignments = (dashboard.data?.assignments || []) as Entity[];
  const reports = (dashboard.data?.reports || []) as Entity[];
  const markets = (catalog.data?.items || []).filter(
    (m) =>
      admin ||
      assignments.some((a) => a.market_id === m.id && enabled(a.active)),
  );
  const coverage = (dashboard.data?.coverage || []) as Entity[];
  const totalProducts = Number(dashboard.data?.productCount || 0);
  const name = (m: Entity) => displayName(m, language);
  const region = (m: Entity) =>
    String((language === "bn" && m.regionBn) || m.regionEn || m.district || "");
  const assigned = (id: unknown) =>
    assignments
      .filter((a) => a.market_id === id && enabled(a.active))
      .map((a) => people.data?.items.find((p) => p.id === a.representative_id))
      .filter((p): p is Entity => !!p && p.status === "ACTIVE");
  const details = (id: unknown) => coverage.find((c) => c.market_id === id);
  const status = (m: Entity) => {
    if (!enabled(m.active)) return "Inactive";
    const c = details(m.id);
    if (!Number(c?.products_today)) return "Awaiting Update";
    return totalProducts > 0 &&
      Number(c?.wholesale_today) >= totalProducts &&
      Number(c?.retail_today) >= totalProducts
      ? "Updated Today"
      : "Partially Updated";
  };
  return {
    loading: dashboard.isLoading || catalog.isLoading || people.isLoading,
    admin,
    user,
    markets,
    assignments,
    reports,
    people,
    dashboard,
    name,
    region,
    assigned,
    status,
    details,
    totalProducts,
    error: dashboard.error || catalog.error || people.error,
  };
}
export function useNumber() {
  const { language } = useLocale();
  return (n: number) =>
    new Intl.NumberFormat(language === "bn" ? "bn-BD" : "en-BD", {
      maximumFractionDigits: 2,
    }).format(n);
}
export function MarketHome() {
  const data = useMarketWorkspace(),
    { t } = useLocale(),
    number = useNumber();
  const active = data.markets.filter((m) => enabled(m.active));
  const complete = active.filter(
    (m) => data.status(m) === "Updated Today",
  ).length;
  const pending = active.filter((m) => data.status(m) !== "Updated Today");
  const percentage = active.length
    ? Math.round((complete / active.length) * 100)
    : 0;
  const corrections = Number(
    data.admin
      ? data.dashboard.data?.pendingCorrections || 0
      : data.reports.filter((r) => r.state === "CONFLICT").length,
  );
  const actions = data.admin
    ? ([
        ["/update-prices", "Update Prices", Pencil],
        ["/markets/manage", "Markets", Store],
        ["/market-representatives", "Representatives", Users],
        ["/market-corrections", "Corrections", ClipboardList],
      ] as const)
    : ([
        ["/update-prices", "Update Prices", Pencil],
        ["/my-markets", "Assigned Markets", Store],
        ["/market-history", "Reporting History", History],
        ["/market-history?tab=drafts", "Drafts", ClipboardList],
      ] as const);
  return (
    <section className="market-workspace">
      <header className="market-greeting">
        <div>
          <h1>
            {t("Welcome back")}, {data.user?.displayName}
          </h1>
        </div>
        <Button asChild variant="secondary">
          <Link
            to={
              data.admin
                ? "/market-corrections"
                : "/market-history?tab=corrections"
            }
            aria-label={t("Market reporting alerts")}
          >
            <Bell size={18} />
          </Link>
        </Button>
      </header>
      <ErrorPanel error={data.error} />
      {data.loading ? (
        <Loading />
      ) : (
        <section className="market-progress">
          <h2>{t("Today's market updates")}</h2>
          <div>
            <strong>
              {number(complete)} / {number(active.length)}
            </strong>
            <b>{number(percentage)}%</b>
          </div>
          <progress
            max={100}
            value={percentage}
            aria-label={t("Update completion")}
          />
          <p>
            {number(pending.length)} · {t("Markets awaiting updates")}
          </p>
          <footer>
            <span>
              {t(data.admin ? "Active representatives" : "Saved drafts")}{" "}
              <strong>
                {number(
                  Number(
                    data.admin
                      ? data.dashboard.data?.activeRepresentatives || 0
                      : data.reports.filter((r) => r.state === "DRAFT").length,
                  ),
                )}
              </strong>
            </span>
            <span>
              {t("Pending corrections")} <strong>{number(corrections)}</strong>
            </span>
          </footer>
        </section>
      )}
      <nav
        className="v7-quick-actions market-actions"
        aria-label={t("Quick actions")}
      >
        {actions.map(([to, label, Icon], i) => (
          <Link key={to} to={to}>
            <span className={"quick-icon tone-" + [0, 2, 3, 1][i]}>
              <Icon size={21} />
            </span>
            <strong>{t(label)}</strong>
          </Link>
        ))}
      </nav>
      <header className="v7-section-heading">
        <h2>{t("Market Update Status")}</h2>
        <Link to={data.admin ? "/markets/manage" : "/my-markets"}>
          {t("View All")}
        </Link>
      </header>
      <div className="market-list">
        {[
          ...pending,
          ...active.filter((m) => data.status(m) === "Updated Today"),
          ...data.markets.filter((m) => !enabled(m.active)),
        ]
          .slice(0, 4)
          .map((m) => (
            <MarketRow key={m.id} row={m} data={data} />
          ))}
      </div>
      {!data.markets.length && !data.dashboard.isLoading && (
        <p>{t("No markets available")}</p>
      )}
    </section>
  );
}
function MarketRow({
  row,
  data,
  full = false,
}: {
  row: Entity;
  data: ReturnType<typeof useMarketWorkspace>;
  full?: boolean;
}) {
  const { t } = useLocale();
  return (
    <article className="market-row">
      <Link className="market-row-main" to={"/markets/manage/" + row.id}>
        <span className="market-icon">
          <Store size={19} />
        </span>
        <span>
          <strong>{data.name(row)}</strong>
          <small>{data.region(row)}</small>
          {full && (
            <small>
              {data
                .assigned(row.id)
                .map((p) => p.displayName)
                .join(", ") || t("No active representative assigned")}
            </small>
          )}
        </span>
        <span className="market-status">{t(data.status(row))}</span>
        <ChevronRight size={16} />
      </Link>
      {full && (
        <div className="market-row-actions">
          {enabled(row.active) && (
            <Link to={"/update-prices?market=" + row.id}>
              {t("Update Prices")}
            </Link>
          )}
          <Link to={"/markets/manage/" + row.id}>{t("View Details")}</Link>
          {data.admin && (
            <details>
              <summary aria-label={t("More")}>···</summary>
              <Link to={"/markets/manage/" + row.id + "/edit"}>
                {t("Edit Market")}
              </Link>
            </details>
          )}
        </div>
      )}
    </article>
  );
}
export function MarketsPage() {
  const data = useMarketWorkspace(),
    { t } = useLocale(),
    number = useNumber();
  const [search, setSearch] = useState(""),
    [filter, setFilter] = useState("All Markets");
  const filters = [
    "All Markets",
    "Updated Today",
    "Awaiting Update",
    "Inactive",
  ];
  const inFilter = (m: Entity, f: string) =>
    f === "All Markets" ||
    data.status(m) === f ||
    (f === "Awaiting Update" && data.status(m) === "Partially Updated");
  const list = data.markets.filter(
    (m) => matches(m, search) && inFilter(m, filter),
  );
  return (
    <section className="market-workspace">
      <PageHeading
        title={data.admin ? "Markets" : "Assigned Markets"}
        description=""
        action={
          data.admin && (
            <Button asChild>
              <Link to="/markets/manage/new">
                <Plus size={16} />
                {t("Add Market")}
              </Link>
            </Button>
          )
        }
      />
      <input
        className="market-search"
        type="search"
        aria-label={t("Search markets")}
        placeholder={t("Search markets")}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      <div className="v7-chips">
        {filters.map((f) => (
          <button
            key={f}
            aria-pressed={filter === f}
            onClick={() => setFilter(f)}
          >
            {t(f)} · {number(data.markets.filter((m) => inFilter(m, f)).length)}
          </button>
        ))}
      </div>
      <ErrorPanel error={data.error} />
      <div className="market-list">
        {list.map((m) => (
          <MarketRow key={m.id} row={m} data={data} full />
        ))}
      </div>
      {!list.length && !data.dashboard.isLoading && (
        <p>{t("No markets match your filters")}</p>
      )}
    </section>
  );
}
export function MarketDetails() {
  const data = useMarketWorkspace(),
    { id } = useParams(),
    { t } = useLocale(),
    number = useNumber();
  const m = data.markets.find((row) => row.id === id),
    c = data.details(id);
  if (!m) return <ErrorPanel error={data.error} />;
  return (
    <section className="market-workspace">
      <Link
        className="market-back"
        to={data.admin ? "/markets/manage" : "/my-markets"}
      >
        ← {t("Markets")}
      </Link>
      <PageHeading title={data.name(m)} translateTitle={false} description="" />
      <section className="card">
        <p>
          <MapPin size={16} /> {data.region(m)} ·{" "}
          {t(enabled(m.active) ? "Active" : "Inactive")}
        </p>
        <p>
          {t("Assigned Markets Representatives")}:{" "}
          {data.admin
            ? data
                .assigned(id)
                .map((p) => p.displayName)
                .join(", ") || t("No active representative assigned")
            : data.user?.displayName}
        </p>
        <p>
          {t("Last Updated")}: {date(c?.latest_on)}
        </p>
        <dl className="market-metrics">
          {[
            ["Products with prices", Number(c?.products_today || 0)],
            [
              "Products awaiting updates",
              Math.max(0, data.totalProducts - Number(c?.products_today || 0)),
            ],
            ["Wholesale", Number(c?.wholesale_today || 0)],
            ["Retail", Number(c?.retail_today || 0)],
          ].map(([label, v]) => (
            <div key={label}>
              <dt>{t(String(label))}</dt>
              <dd>{number(Number(v))}</dd>
            </div>
          ))}
        </dl>
      </section>
      <div className="actions">
        {enabled(m.active) && (
          <Button asChild>
            <Link to={"/update-prices?market=" + id}>{t("Update Prices")}</Link>
          </Button>
        )}
        <Button asChild variant="secondary">
          <Link to={"/market-history?market=" + id}>
            {t("Reporting History")}
          </Link>
        </Button>
        {data.admin && (
          <>
            <Button asChild variant="secondary">
              <Link to={"/market-representatives?market=" + id}>
                {t("Manage Assignments")}
              </Link>
            </Button>
            <Button asChild variant="secondary">
              <Link to={"/markets/manage/" + id + "/edit"}>
                {t("Edit Market")}
              </Link>
            </Button>
          </>
        )}
      </div>
    </section>
  );
}
export function MarketEditor() {
  const { id } = useParams();
  const data = useMarketWorkspace();
  const row = data.markets.find((m) => m.id === id);
  if (id && !row)
    return (
      <>
        <ErrorPanel error={data.error} />
        {data.dashboard.isLoading && <Loading />}
      </>
    );
  return <MarketForm key={id || "new"} row={row} />;
}
function MarketForm({ row }: { row?: Entity }) {
  const validation=useLocalizedValidation();
  const { t } = useLocale(),
    navigate = useNavigate(),
    command = useCommand();
  const [active, setActive] = useState(enabled(row?.active));
  return (
    <section className="market-workspace">
      <Link className="market-back" to="/markets/manage">
        ← {t("Markets")}
      </Link>
      <PageHeading title={row ? "Edit Market" : "Add Market"} description="" />
      <form {...validation}
        className="card market-form"
        onSubmit={async (e) => {
          e.preventDefault();
          const values = Object.fromEntries(new FormData(e.currentTarget));
          const result = await command.run(
            "/v5/catalog/markets" + (row ? "/" + row.id : ""),
            {
              ...values,
              district: values.regionEn,
              location: values.regionEn,
              active,
              metadataOnly: true,
            },
          );
          if (result) navigate("/markets/manage");
        }}
      >
        {[
          ["nameBn", "Market name in Bangla"],
          ["nameEn", "Market name in English"],
          ["regionBn", "Region in Bangla"],
          ["regionEn", "Region in English"],
        ].map(([key, label]) => (
          <label key={key} className="field">
            {t(label)}
            <input
              name={key}
              defaultValue={String(row?.[key] || "")}
              maxLength={120}
              required
            />
          </label>
        ))}
        <label>
          <input
            type="checkbox"
            checked={active}
            onChange={(e) => setActive(e.target.checked)}
          />{" "}
          {t("Active")}
        </label>
        <ErrorPanel error={command.error} />
        <Button type="submit" disabled={command.pending}>
          {t("Save")}
        </Button>
      </form>
    </section>
  );
}
export function MarketSelector({
  markets,
  market,
  onChange,
  name,
}: {
  markets: Entity[];
  market: string;
  onChange: (id: string) => void;
  name: (row: Entity) => string;
}) {
  const { t } = useLocale(),
    [search, setSearch] = useState("");
  return (
    <div className="market-select">
      <input
        type="search"
        aria-label={t("Search markets")}
        placeholder={t("Search markets")}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      <select
        aria-label={t("Market")}
        value={market}
        onChange={(e) => onChange(e.target.value)}
      >
        <option value="">{t("Select Market")}</option>
        {markets
          .filter((m) => m.id === market || matches(m, search))
          .map((m) => (
            <option key={m.id} value={m.id}>
              {name(m)}
            </option>
          ))}
      </select>
    </div>
  );
}
export function businessDate(value: unknown) {
  return String(value || today());
}
export function marketQuery(market: string, observedOn: string) {
  return new URLSearchParams({ marketId: market, observedOn }).toString();
}
export function useSelectedMarket() {
  return useSearchParams()[0].get("market") || "";
}
