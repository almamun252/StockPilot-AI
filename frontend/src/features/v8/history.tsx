import { useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { ChevronRight, ClipboardList } from "lucide-react";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { PageHeading, ErrorPanel, Loading } from "@/components/common";
import { Button } from "@/components/ui/button";
import { useCommand } from "@/features/workspace/shared";
import { ProductImage } from "@/features/v7/ProductImage";
import { displayName } from "@/features/v5/names";
import { date } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
import { useMarketWorkspace, useNumber } from "./markets";

export function ReportHistory({
  corrections = false,
}: {
  corrections?: boolean;
}) {
  const data = useMarketWorkspace(),
    { t, language } = useLocale(),
    number = useNumber();
  const [query, setQuery] = useSearchParams(),
    [page, setPage] = useState(0),
    [search, setSearch] = useState(""),
    [day, setDay] = useState(""),
    [status, setStatus] = useState("");
  const reportPage = useApi<Entity[]>("/v5/report-page?page=" + page);
  const catalog = useApi<Page<Entity>>("/v5/catalog/products?size=100");
  const tab = query.get("tab") || (corrections ? "pending" : "all"),
    market = query.get("market") || "";
  const tabs = corrections
    ? [
        ["pending", "Pending"],
        ["reviewed", "Reviewed"],
        ["approved", "Approved"],
        ["rejected", "Rejected"],
      ]
    : [
        ["all", "All Reports"],
        ["submitted", "Submitted"],
        ["drafts", "Drafts"],
        ["corrections", "Corrections"],
      ];
  const product = (row: Entity) =>
    displayName(
      catalog.data?.items.find((p) => p.id === row.product_id) || {},
      language,
    );
  const marketName = (row: Entity) =>
    data.name(data.markets.find((m) => m.id === row.market_id) || {});
  const reporter = (row: Entity) =>
    String(
      row.reporter ||
        data.people.data?.items.find((p) => p.id === row.submitted_by)
          ?.displayName ||
        (row.submitted_by === data.user?.id ? data.user?.displayName : "") ||
        t("Reporter"),
    );
  const isCorrection = (r: Entity) => r.state === "CONFLICT" || !!r.corrects;
  const filtered = (reportPage.data || []).filter((r) => {
    if (
      (market && market !== r.market_id) ||
      (day && day !== r.observed_on) ||
      (status && status !== r.state)
    )
      return false;
    if (
      search &&
      ![marketName(r), product(r), reporter(r), r.observed_on]
        .join(" ")
        .toLowerCase()
        .includes(search.toLowerCase())
    )
      return false;
    if (corrections && !isCorrection(r)) return false;
    switch (tab) {
      case "submitted":
        return r.state === "PUBLISHED" || r.state === "SUPERSEDED";
      case "drafts":
        return r.state === "DRAFT";
      case "corrections":
        return isCorrection(r);
      case "pending":
        return r.state === "CONFLICT";
      case "reviewed":
        return r.verification === "VERIFIED" || r.verification === "REJECTED";
      case "approved":
        return r.verification === "VERIFIED";
      case "rejected":
        return r.state === "REJECTED";
      default:
        return true;
    }
  });
  const groups = new Map<string, Entity[]>();
  for (const row of filtered) {
    const key = corrections
      ? String(row.id)
      : JSON.stringify([
          row.market_id,
          row.observed_on,
          row.submitted_by,
          row.state,
        ]);
    const existing = groups.get(key) || [];
    existing.push(row);
    groups.set(key, existing);
  }
  return (
    <section className="market-workspace">
      <PageHeading
        title={corrections ? "Review Corrections" : "Reporting History"}
        description=""
      />
      <input
        type="search"
        className="market-search"
        aria-label={t("Search history")}
        placeholder={t("Search history")}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      <details className="card compact-filters">
        <summary>{t("Filters")}</summary>
        <label className="field">
          {t("Observation date")}
          <input
            type="date"
            value={day}
            onChange={(e) => setDay(e.target.value)}
          />
        </label>
        <label className="field">
          {t("Market")}
          <select
            value={market}
            onChange={(e) => {
              const next = new URLSearchParams(query);
              next.set("market", e.target.value);
              setQuery(next);
            }}
          >
            <option value="">{t("All Markets")}</option>
            {data.markets.map((m) => (
              <option key={m.id} value={String(m.id)}>
                {data.name(m)}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          {t("Status")}
          <select value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="">{t("All")}</option>
            {["PUBLISHED", "DRAFT", "CONFLICT", "REJECTED", "SUPERSEDED"].map(
              (v) => (
                <option key={v} value={v}>
                  {t(v)}
                </option>
              ),
            )}
          </select>
        </label>
      </details>
      <div className="v7-chips">
        {tabs.map(([value, label]) => (
          <button
            key={value}
            aria-pressed={tab === value}
            onClick={() => {
              const next = new URLSearchParams(query);
              next.set("tab", value);
              setQuery(next);
              setPage(0);
            }}
          >
            {t(label)}
          </button>
        ))}
      </div>
      <ErrorPanel error={reportPage.error || data.error} />
      {reportPage.isLoading && <Loading />}
      <div className="market-list">
        {[...groups.entries()].map(([key, rows]) => {
          const first = rows[0],
            ids = rows.map((r) => r.id).join(",");
          return (
            <Link
              key={key}
              className="market-row market-row-main"
              to={
                corrections
                  ? "/market-corrections/" + first.id
                  : "/market-history/" +
                    first.id +
                    "?rows=" +
                    encodeURIComponent(ids) +
                    (first.state === "DRAFT" &&
                    first.submitted_by === data.user?.id
                      ? "&drafts=true"
                      : "")
              }
            >
              <span className="market-icon">
                <ClipboardList size={18} />
              </span>
              <span>
                <strong>{marketName(first)}</strong>
                <small>
                  {date(first.observed_on)} · {reporter(first)}
                </small>
                <small>
                  {corrections
                    ? product(first) +
                      " · " +
                      (first.price_micro == null
                        ? t("Price Unavailable")
                        : number(Number(first.price_micro) / 1e6) + " ৳")
                    : number(new Set(rows.map((r) => r.product_id)).size) +
                      " " +
                      t("Products")}
                </small>
              </span>
              <span className="market-status">
                {t(String(first.state))}
                {corrections && first.originalPriceMicro != null && (
                  <small>
                    {t("Original price")}:{" "}
                    {number(Number(first.originalPriceMicro) / 1e6)} ৳
                  </small>
                )}
              </span>
              <ChevronRight size={16} />
            </Link>
          );
        })}
      </div>
      {!reportPage.isLoading && !groups.size && (
        <div className="v7-empty">
          <p>{t("No reports match your filters")}</p>
          {!corrections && (
            <Button asChild>
              <Link to="/update-prices">{t("Update Prices")}</Link>
            </Button>
          )}
        </div>
      )}
      {(page > 0 || reportPage.data?.length === 100) && (
        <div className="actions">
          <Button
            variant="secondary"
            disabled={page === 0}
            onClick={() => setPage((p) => p - 1)}
          >
            {t("Previous")}
          </Button>
          <Button
            variant="secondary"
            disabled={reportPage.data?.length !== 100}
            onClick={() => setPage((p) => p + 1)}
          >
            {t("Next")}
          </Button>
        </div>
      )}
    </section>
  );
}
export function ReportDetails({
  corrections = false,
}: {
  corrections?: boolean;
}) {
  const { id } = useParams(),
    [query] = useSearchParams(),
    { t } = useLocale();
  const ids = (query.get("rows") || id || "")
    .split(",")
    .filter(Boolean)
    .slice(0, 100);
  return (
    <section className="market-workspace">
      <Link
        className="market-back"
        to={corrections ? "/market-corrections" : "/market-history"}
      >
        ← {t(corrections ? "Corrections" : "Reporting History")}
      </Link>
      <PageHeading
        title={corrections ? "Correction Details" : "Report Details"}
        description=""
      />
      {query.get("drafts") === "true" && (
        <Button asChild>
          <Link
            to={"/update-prices?draft=" + encodeURIComponent(ids.join(","))}
          >
            {t("Load draft")}
          </Link>
        </Button>
      )}
      {ids.map((row) => (
        <Observation key={row} id={row} />
      ))}
    </section>
  );
}
function auditNotes(details: unknown): string[] {
  try {
    const row = typeof details === "string" ? JSON.parse(details) : details;
    if (!row || typeof row !== "object") return [];
    const warnings = Array.isArray(row.warnings)
      ? row.warnings.filter((w: unknown): w is string => typeof w === "string")
      : [];
    return typeof row.reason === "string" && row.reason
      ? [row.reason, ...warnings]
      : warnings;
  } catch {
    return [];
  }
}

function Observation({ id }: { id: string }) {
  const data = useMarketWorkspace(),
    { t, language } = useLocale(),
    number = useNumber(),
    command = useCommand();
  const q = useApi<Entity>("/v5/report-detail/" + id),
    catalog = useApi<Page<Entity>>("/v5/catalog/products?size=100");
  const [reason, setReason] = useState("");
  const row = q.data,
    original = row?.original as Entity | undefined;
  if (!row)
    return (
      <>
        <ErrorPanel error={q.error} />
        {q.isLoading && <Loading />}
      </>
    );
  return (
    <article className="market-review-row">
      <header>
        <ProductImage productId={row.product_id} />
        <div>
          <strong>
            {displayName(
              catalog.data?.items.find((p) => p.id === row.product_id) || {},
              language,
            )}
          </strong>
          <small>
            {data.name(data.markets.find((m) => m.id === row.market_id) || {})}{" "}
            · {date(row.observed_on)}
          </small>
        </div>
        <span>
          {row.price_micro == null
            ? t("Price Unavailable")
            : number(Number(row.price_micro) / 1e6) + " ৳"}
        </span>
      </header>
      <p>
        {t(row.price_type === "RETAIL" ? "Retail" : "Wholesale")} ·{" "}
        {t(String(row.state))} · {t(String(row.verification))}
      </p>
      <p>
        {t("Reporter")}: {String(row.reporter || t("Unavailable"))}
      </p>
      {!!row.reviewer && (
        <p>
          {t("Reviewer")}: {String(row.reviewer)}
        </p>
      )}
      {!!row.source_note && (
        <p>
          {t("Recorded source")}: {String(row.source_note)}
        </p>
      )}
      {!!row.reason && (
        <p>
          {t("Reason")}: {String(row.reason)}
        </p>
      )}
      {original && (
        <p>
          {t("Original price")}:{" "}
          {number(Number(original.price_micro_bdt) / 1e6)} ৳
        </p>
      )}
      <details>
        <summary>{t("Audit history")}</summary>
        <ul>
          {((row.events as Entity[]) || []).map((event, i) => (
            <li key={i}>
              {t(String(event.action))} · {date(event.at)}
              {auditNotes(event.details).map((note, index) => (
                <p key={index}>{t(note)}</p>
              ))}
            </li>
          ))}
        </ul>
      </details>
      {row.state === "DRAFT" && row.submitted_by === data.user?.id && (
        <div className="actions">
          <Button asChild>
            <Link
              to={"/update-prices?draft=" + id + "&market=" + row.market_id}
            >
              {t("Load draft")}
            </Link>
          </Button>
          <Button
            variant="secondary"
            onClick={() => {
              if (window.confirm(t("Discard this draft?")))
                void command.run("/v5/reports/discard/" + id, {});
            }}
          >
            {t("Discard draft")}
          </Button>
        </div>
      )}
      {data.admin &&
        ["CONFLICT", "PUBLISHED", "DRAFT"].includes(String(row.state)) && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const action = (
                e.nativeEvent as SubmitEvent
              ).submitter?.getAttribute("value");
              if (action)
                void command.run("/v5/review/" + id, { action, reason });
            }}
          >
            <label className="field">
              {t("Review reason")}
              <input
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                required
                maxLength={500}
              />
            </label>
            <div className="actions">
              <Button type="submit" value="VERIFY" disabled={command.pending}>
                {t("VERIFY")}
              </Button>
              <Button
                type="submit"
                variant="secondary"
                value="REJECT"
                disabled={command.pending}
              >
                {t("REJECT")}
              </Button>
            </div>
          </form>
        )}
      <ErrorPanel error={command.error} />
    </article>
  );
}
