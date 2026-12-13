import { marketEntryMessage } from "@/api/feedback";
import { useQueries } from "@tanstack/react-query";
import { api } from "@/api/client";
import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ChevronDown } from "lucide-react";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { Button } from "@/components/ui/button";
import { ErrorPanel, PageHeading } from "@/components/common";
import { useCommand } from "@/features/workspace/shared";
import { ProductImage } from "@/features/v7/ProductImage";
import { displayName } from "@/features/v5/names";
import { date, today } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
import {
  enabled,
  MarketSelector,
  marketQuery,
  matches,
  useMarketWorkspace,
  useNumber,
} from "./markets";

const types = ["WHOLESALE", "RETAIL"] as const;
type PriceType = (typeof types)[number];
type Entry = {
  id?: string;
  productId: string;
  priceType: PriceType;
  priceBdtPerKg: string;
  availability?: string;
  sourceNote?: string;
  reason?: string;
  confirmedAnomaly?: boolean;
  corrects?: string;
};
type Problem = { row: number; message: string };
type ReportResult = { saved: Entity[]; errors: Problem[] };
const keyFor = (id: unknown, type: unknown) => id + "|" + type;
const hasValue = (entry: Entry) =>
  !!entry.priceBdtPerKg.trim() || entry.availability === "UNAVAILABLE";
const latinDigits = (value: string) =>
  value.replace(/[০-৯]/g, (d) => String("০১২৩৪৫৬৭৮৯".indexOf(d)));
const decimalMicro = (value: unknown) => {
  if (value == null) return "";
  const digits = String(value).padStart(7, "0");
  return digits.slice(0, -6) + "." + digits.slice(-6);
};
export function PriceEntry() {
  const data = useMarketWorkspace(),
    { t, language } = useLocale(),
    number = useNumber();
  const [query] = useSearchParams(),
    command = useCommand(),
    reviewCommand = useCommand();
  const [market, setMarket] = useState(query.get("market") || ""),
    [observed, setObserved] = useState(today),
    [mode, setMode] = useState("BOTH");
  const [entries, setEntries] = useState<Record<string, Entry>>({}),
    [source, setSource] = useState(""),
    [search, setSearch] = useState(""),
    [category, setCategory] = useState(""),
    [pendingOnly, setPendingOnly] = useState(false);
  const [preview, setPreview] = useState<ReportResult>(),
    [receipt, setReceipt] = useState<ReportResult>(),
    [draftResult, setDraftResult] = useState<ReportResult>();
  const [selectedRows, setSelectedRows] = useState<Entry[]>([]);
  const [validation, setValidation] = useState<ReportResult>();
  const loaded = useRef("");
  const draftIds = (query.get("draft") || "")
    .split(",")
    .filter(Boolean)
    .slice(0, 100);
  const draftsQuery = useQueries({
    queries: draftIds.map((id) => ({
      queryKey: ["api", "/v5/report-detail/" + id],
      queryFn: () => api<Entity>("/v5/report-detail/" + id),
    })),
  });
  const savedDrafts = draftsQuery
    .map((q) => q.data)
    .filter((row): row is Entity => !!row);
  const products = useApi<Page<Entity>>("/v5/catalog/products?size=100");
  const categories = useApi<Page<Entity>>(
    "/v5/catalog/product-categories?size=100",
  );
  const previous = useApi<Entity[]>(
    "/v5/previous?" + marketQuery(market, observed),
    !!market && !!observed,
  );
  const editorTypes = types.filter((type) => mode === "BOTH" || mode === type);
  const activeProducts = (products.data?.items || []).filter((p) =>
    enabled(p.active),
  );
  const entriesForMode = Object.values(entries).filter(
    (e) => editorTypes.includes(e.priceType) && hasValue(e),
  );
  const complete = new Set(
    activeProducts
      .filter((p) =>
        editorTypes.every((type) =>
          entriesForMode.some(
            (e) => e.productId === p.id && e.priceType === type,
          ),
        ),
      )
      .map((p) => p.id),
  );
  const authorized = data.markets.filter((m) => enabled(m.active));
  const name = (id: unknown) =>
    displayName(activeProducts.find((p) => p.id === id) || {}, language);
  const marketName = data.name(data.markets.find((m) => m.id === market) || {});
  const editable = authorized.some((m) => m.id === market);
  useEffect(() => {
    const draftId = query.get("draft");
    if (!draftId || loaded.current === draftId) return;
    const ids = draftId.split(",");
    const drafts = savedDrafts.filter(
      (r) =>
        ids.includes(String(r.id)) &&
        r.state === "DRAFT" &&
        r.submitted_by === data.user?.id,
    );
    if (!drafts.length) return;
    const first = drafts[0];
    const rows = drafts.filter(
      (r) =>
        r.market_id === first.market_id && r.observed_on === first.observed_on,
    );
    setMarket(String(first.market_id));
    setObserved(String(first.observed_on));
    setEntries(
      Object.fromEntries(
        rows.map((r) => [
          keyFor(r.product_id, r.price_type),
          {
            id: String(r.id),
            productId: String(r.product_id),
            priceType: r.price_type as PriceType,
            priceBdtPerKg: decimalMicro(r.price_micro),
            availability: String(r.availability),
            sourceNote: String(r.source_note || ""),
            reason: String(r.reason || ""),
            corrects: String(r.corrects || ""),
          },
        ]),
      ),
    );
    loaded.current = draftId;
  }, [query, savedDrafts, data.user?.id]);
  const change = (id: string, type: PriceType, patch: Partial<Entry>) =>
    setEntries((old) => {
      const key = keyFor(id, type);
      return {
        ...old,
        [key]: {
          ...(old[key] || {
            productId: id,
            priceType: type,
            priceBdtPerKg: "",
          }),
          ...patch,
        },
      };
    });
  const changeContext = (update: () => void) => {
    if (
      !Object.values(entries).some(hasValue) ||
      window.confirm(
        t(
          "Switch context and clear values from this editor? Saved drafts remain available.",
        ),
      )
    ) {
      setEntries({});
      setDraftResult(undefined);
      setValidation(undefined);
      update();
    }
  };
  const body = (rows: Entry[]) => ({
    marketId: market,
    observedOn: observed,
    rows: rows.map((e) => ({
      ...e,
      sourceNote: e.sourceNote?.trim() || source.trim(),
    })),
  });
  async function saveDraft(rows: Entry[]) {
    const result = await command.run<ReportResult>(
      "/v5/reports/draft",
      body(rows),
    );
    if (!result) return;
    setDraftResult(result);
    for (const row of result.saved)
      change(String(row.product_id), row.price_type as PriceType, {
        id: String(row.id),
      });
    if (preview) setPreview(undefined);
  }
  async function review() {
    const result = await reviewCommand.run<ReportResult>(
      "/v5/reports/preview",
      body(entriesForMode),
    );
    if (result) {
      setSelectedRows(entriesForMode);
      setValidation(result);
      setPreview(result);
      setDraftResult(undefined);
      window.scrollTo(0, 0);
    }
  }
  async function publish() {
    // A successful receipt ends this review so repeated taps cannot publish it again.
    const result = await command.run<ReportResult>(
      "/v5/reports/publish",
      body(selectedRows),
    );
    if (result) {
      setReceipt(result);
      setPreview(undefined);
    }
  }
  const problems = (value?: ReportResult) =>
    value?.errors.map((error, i) => (
      <li key={i}>
        {name((preview ? selectedRows : entriesForMode)[error.row]?.productId)}{" "}
        · {t(marketEntryMessage(error.message))}
      </li>
    ));
  const canReview = editable && !!observed && entriesForMode.length > 0;
  if (receipt) {
    const published = receipt.saved.filter(
      (r) => r.state === "PUBLISHED" && r.availability !== "UNAVAILABLE",
    ).length;
    const unavailable = receipt.saved.filter(
      (r) => r.state === "PUBLISHED" && r.availability === "UNAVAILABLE",
    ).length;
    const corrections = receipt.saved.filter(
      (r) => r.state === "CONFLICT",
    ).length;
    return (
      <section className="market-workspace">
        <PageHeading
          title={
            receipt.saved.length ? "Report Result" : "Report not submitted"
          }
          description=""
        />
        <div className="card" role="status">
          <strong>
            {marketName} · {date(observed)}
          </strong>
          <p>
            {t("Recorded observations")}: {number(published)} ·{" "}
            {t("Pending corrections")}: {number(corrections)} ·{" "}
            {t("Unavailable prices")}: {number(unavailable)}
          </p>
          <ul>
            {receipt.errors.map((err, i) => (
              <li key={i}>
                {name(selectedRows[err.row]?.productId)} · {t(marketEntryMessage(err.message))}
              </li>
            ))}
          </ul>
        </div>
        <div className="actions">
          <Button asChild>
            <Link to="/market-history">{t("Reporting History")}</Link>
          </Button>
          <Button
            variant="secondary"
            onClick={() => {
              setEntries(
                Object.fromEntries(
                  selectedRows
                    .filter((_, i) =>
                      receipt.errors.some((err) => err.row === i),
                    )
                    .map((row) => [keyFor(row.productId, row.priceType), row]),
                ),
              );
              setReceipt(undefined);
            }}
          >
            {t("Back to Edit")}
          </Button>
        </div>
      </section>
    );
  }
  if (preview) {
    const blocked =
      preview.errors.length > 0 ||
      preview.saved.some((row) => row.needsAcknowledgment === true);
    return (
      <section className="market-workspace">
        <PageHeading title="Review Prices" description="" />
        <section className="card market-report-summary">
          <strong>
            {marketName} · {date(observed)}
          </strong>
          <p>
            {t(
              mode === "BOTH"
                ? "Both"
                : mode === "WHOLESALE"
                  ? "Wholesale"
                  : "Retail",
            )}{" "}
            · {number(selectedRows.length)} {t("Entered observations")} ·{" "}
            {number(complete.size)} {t("Completed products")}
          </p>
          <p>
            {t("Unavailable prices")}:{" "}
            {number(
              selectedRows.filter((e) => e.availability === "UNAVAILABLE")
                .length,
            )}{" "}
            · {t("Missing required information")}:{" "}
            {number(preview.errors.length)} · {t("Pending corrections")}:{" "}
            {number(preview.saved.filter((r) => r.state === "CONFLICT").length)}
          </p>
          {source && (
            <p>
              {t("Common source")}: {source}
            </p>
          )}
        </section>
        {preview.errors.length > 0 && (
          <ul className="notice">{problems(preview)}</ul>
        )}
        <div className="market-list">
          {preview.saved.map((row) => {
            const index = Number(row.row),
              entry = selectedRows[index];
            if (!entry) return null;
            const warnings = (row.warnings || []) as string[];
            return (
              <article
                className="market-review-row"
                key={keyFor(entry.productId, entry.priceType)}
              >
                <header>
                  <ProductImage productId={entry.productId} />
                  <strong>{name(entry.productId)}</strong>
                  <span>
                    {t(
                      entry.priceType === "WHOLESALE" ? "Wholesale" : "Retail",
                    )}{" "}
                    ·{" "}
                    {entry.availability === "UNAVAILABLE"
                      ? t("Price Unavailable")
                      : number(Number(entry.priceBdtPerKg)) + " ৳"}
                  </span>
                </header>
                {(entry.sourceNote || source) && (
                  <small>
                    {t("Recorded source")}: {entry.sourceNote || source}
                  </small>
                )}
                {row.state === "CONFLICT" && (
                  <p className="notice">
                    {t("Correction requires administrator review")}
                  </p>
                )}
                {warnings.map((w) => (
                  <p className="notice" key={w}>
                    {t(w)}
                  </p>
                ))}
                {row.needsAcknowledgment === true && (
                  <p>
                    {t(
                      "Add an explanation and acknowledge the anomaly in Details before confirming.",
                    )}
                  </p>
                )}
              </article>
            );
          })}
        </div>
        <ErrorPanel error={command.error} />
        <div className="market-sticky">
          <Button variant="secondary" onClick={() => setPreview(undefined)}>
            {t("Back to Edit")}
          </Button>
          <Button
            variant="secondary"
            disabled={command.pending}
            onClick={() => void saveDraft(selectedRows)}
          >
            {t("Save Draft")}
          </Button>
          <Button
            disabled={blocked || command.pending}
            onClick={() => void publish()}
          >
            {t("Confirm Submission")}
          </Button>
        </div>
      </section>
    );
  }
  return (
    <section className="market-workspace">
      <PageHeading title="Update Prices" description="" />
      <section className="card market-entry-context">
        <details className="market-context-picker" open={!market || undefined}>
          <summary>
            <span>
              {marketName || t("Select Market")} <small>{date(observed)}</small>
            </span>
            <ChevronDown size={16} />
          </summary>
          <MarketSelector
            markets={authorized}
            market={market}
            name={data.name}
            onChange={(m) => changeContext(() => setMarket(m))}
          />
          <label className="field">
            {t("Observation date")}
            <input
              type="date"
              max={businessDate(data.dashboard.data?.today)}
              value={observed}
              onChange={(e) => {
                const value = e.target.value;
                changeContext(() => setObserved(value));
              }}
            />
          </label>
        </details>
        <div className="v7-chips" role="group" aria-label={t("Price type")}>
          {[
            ["WHOLESALE", "Wholesale"],
            ["RETAIL", "Retail"],
            ["BOTH", "Both"],
          ].map(([value, label]) => (
            <button
              key={value}
              aria-pressed={value === mode}
              onClick={() => setMode(value)}
            >
              {t(label)}
            </button>
          ))}
        </div>
        <label className="field">
          {t("Common source")}
          <input
            maxLength={500}
            value={source}
            onChange={(e) => setSource(e.target.value)}
            placeholder={t("Source note")}
          />
        </label>
      </section>
      {market && !editable && !data.dashboard.isLoading && (
        <p role="alert">{t("Select an assigned active market")}</p>
      )}
      {editable && (
        <>
          <div className="card market-entry-progress">
            <strong>
              {t("Completed products")} · {number(complete.size)} /{" "}
              {number(activeProducts.length)}
            </strong>
            <progress
              max={Math.max(1, activeProducts.length)}
              value={complete.size}
            />
            <small>
              {t("Missing entries")}:{" "}
              {number(
                Math.max(
                  0,
                  activeProducts.length * editorTypes.length -
                    entriesForMode.length,
                ),
              )}{" "}
              · {t("Unavailable prices")}:{" "}
              {number(
                entriesForMode.filter((e) => e.availability === "UNAVAILABLE")
                  .length,
              )}
            </small>
          </div>
          <input
            type="search"
            className="market-search"
            aria-label={t("Search products")}
            placeholder={t("Search products")}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <div className="v7-chips">
            <button aria-pressed={!category} onClick={() => setCategory("")}>
              {t("All")}
            </button>
            {categories.data?.items.map((c) => (
              <button
                key={c.id}
                aria-pressed={category === c.id}
                onClick={() => setCategory(String(c.id))}
              >
                {displayName(c, language)}
              </button>
            ))}
            <button
              aria-pressed={pendingOnly}
              onClick={() => setPendingOnly((v) => !v)}
            >
              {t("Pending products")}
            </button>
          </div>
          <div className="market-list">
            {activeProducts
              .filter(
                (p) =>
                  matches(p, search) &&
                  (!category || (p.categoryId || p.category_id) === category) &&
                  (!pendingOnly || !complete.has(p.id)),
              )
              .map((p) => (
                <article className="market-price-editor" key={p.id}>
                  <div className="market-price-line">
                    <div className="market-product">
                      <ProductImage product={p} />
                      <span>
                        <strong>{displayName(p, language)}</strong>
                        <small>{t("kg")}</small>
                      </span>
                    </div>
                    {editorTypes.map((type) => {
                      const entry = entries[keyFor(p.id, type)],
                        ref = previous.data?.find(
                          (r) => r.productId === p.id && r.priceType === type,
                        );
                      const label = t(
                        type === "WHOLESALE" ? "Wholesale" : "Retail",
                      );
                      return (
                        <label key={type}>
                          {label}
                          <input
                            aria-label={displayName(p, language) + " " + label}
                            inputMode="decimal"
                            value={entry?.priceBdtPerKg || ""}
                            disabled={entry?.availability === "UNAVAILABLE"}
                            onChange={(e) =>
                              change(String(p.id), type, {
                                priceBdtPerKg: latinDigits(e.target.value),
                              })
                            }
                          />
                          {ref && (
                            <small>
                              {t("Previous price")}:{" "}
                              {number(Number(ref.priceBdtPerKg))} ৳
                            </small>
                          )}
                        </label>
                      );
                    })}
                  </div>
                  {validation?.errors
                    .filter(
                      (error) => selectedRows[error.row]?.productId === p.id,
                    )
                    .map((error, i) => (
                      <p className="notice" key={i}>
                        {t(marketEntryMessage(error.message))}
                      </p>
                    ))}
                  {validation?.saved
                    .filter((row) => row.product_id === p.id)
                    .flatMap((row) => (row.warnings || []) as string[])
                    .map((warning, i) => (
                      <p className="notice" key={i}>
                        {t(warning)}
                      </p>
                    ))}
                  <details>
                    <summary>
                      {t("Details")} <ChevronDown size={14} />
                    </summary>
                    {editorTypes.map((type) => {
                      const entry = entries[keyFor(p.id, type)];
                      return (
                        <fieldset key={type}>
                          <legend>
                            {t(type === "WHOLESALE" ? "Wholesale" : "Retail")}
                          </legend>
                          <label>
                            <input
                              type="checkbox"
                              checked={entry?.availability === "UNAVAILABLE"}
                              onChange={(e) =>
                                change(String(p.id), type, {
                                  availability: e.target.checked
                                    ? "UNAVAILABLE"
                                    : "AVAILABLE",
                                })
                              }
                            />{" "}
                            {t("Price Unavailable")}
                          </label>
                          <label className="field">
                            {t("Source override")}
                            <input
                              value={entry?.sourceNote || ""}
                              maxLength={500}
                              onChange={(e) =>
                                change(String(p.id), type, {
                                  sourceNote: e.target.value,
                                })
                              }
                            />
                          </label>
                          <label className="field">
                            {t("Explanation or correction reason")}
                            <input
                              value={entry?.reason || ""}
                              maxLength={500}
                              onChange={(e) =>
                                change(String(p.id), type, {
                                  reason: e.target.value,
                                })
                              }
                            />
                          </label>
                          <label>
                            <input
                              type="checkbox"
                              checked={entry?.confirmedAnomaly === true}
                              onChange={(e) =>
                                change(String(p.id), type, {
                                  confirmedAnomaly: e.target.checked,
                                })
                              }
                            />{" "}
                            {t("Acknowledge anomaly")}
                          </label>
                        </fieldset>
                      );
                    })}
                  </details>
                </article>
              ))}
          </div>
        </>
      )}
      <ErrorPanel
        error={
          command.error ||
          reviewCommand.error ||
          data.error ||
          draftsQuery.find((q) => q.error)?.error
        }
      />
      {draftResult && (
        <div className="notice" role="status">
          {t("Saved entries")}: {number(draftResult.saved.length)}
          <ul>{problems(draftResult)}</ul>
          <Link to="/market-history?tab=drafts">{t("Drafts")}</Link>
        </div>
      )}
      <div className="market-sticky">
        <Button
          variant="secondary"
          disabled={!canReview || command.pending || reviewCommand.pending}
          onClick={() => void saveDraft(entriesForMode)}
        >
          {t("Save Draft")}
        </Button>
        <Button
          disabled={!canReview || command.pending || reviewCommand.pending}
          onClick={() => void review()}
        >
          {t("Review Prices")}
        </Button>
      </div>
    </section>
  );
}
function businessDate(value: unknown) {
  return String(value || today());
}
