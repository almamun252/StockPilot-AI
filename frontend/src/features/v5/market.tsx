import { marketEntryMessage } from "@/api/feedback";
import { displayName } from "./names";
import { api, params } from "@/api/client";
import { useState, useEffect, useRef } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { useSession } from "@/features/auth/session";
import { useCommand } from "@/features/workspace/shared";
import { Card, PageHeading, ErrorPanel, Stat } from "@/components/common";
import { Button } from "@/components/ui/button";
import { today, date, amount } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
export function RepresentativeWorkspace() {
  const { t, language } = useLocale(),
    { user } = useSession(),
    where = useLocation(),
    navigate = useNavigate(),
    command = useCommand();
  const admin = ["SYSTEM_ADMIN", "MARKET_ADMIN"].includes(user?.role || "");
  const state = useApi<Entity>("/v5/reporting"),
    markets = useApi<Page<Entity>>("/v5/catalog/markets?size=100"),
    products = useApi<Page<Entity>>("/v5/catalog/products?size=100"),
    people = useApi<Page<Entity>>(
      "/users?role=MARKET_REPRESENTATIVE&size=100",
      admin,
    );
  const assignments = (state.data?.assignments || []) as Entity[],
    reports = (state.data?.reports || []) as Entity[];
  const choices = (markets.data?.items || []).filter(
    (m) =>
      m.active !== false &&
      (admin ||
        assignments.some(
          (a) => a.market_id === m.id && Number(a.active) === 1,
        )),
  );
  const [chosen, setMarket] = useState(
      () => new URLSearchParams(where.search).get("market") || "",
    ),
    [observed, setDate] = useState(today()),
    [search, setSearch] = useState(""),
    [updated, setUpdated] = useState("ALL"),
    [entries, setEntries] = useState<Record<string, Entity>>({}),
    [review, setReview] = useState(false),
    [result, setResult] = useState<Entity>(),
    [representative, setRepresentative] = useState(""),
    [active, setActive] = useState(true),
    [filter, setFilter] = useState(""),
    [audit, setAudit] = useState<Entity[]>(),
    [historyPage, setHistoryPage] = useState(0),
    [reportFilters, setReportFilters] = useState<Record<string, string>>({});
  const market = chosen
    ? choices.some((m) => m.id === chosen)
      ? chosen
      : ""
    : String(choices[0]?.id || "");
  const previousRows = useApi<Entity[]>(
    "/v5/previous" + params({ marketId: market, observedOn: observed }),
    !!market && editingPath(where.pathname),
  );
  const history =
      where.pathname.includes("history") ||
      where.pathname.includes("management"),
    editing = where.pathname.includes("update"),
    myMarkets = where.pathname.includes("my-markets");
  const name = (kind: "market" | "product", id: unknown) =>
    displayName(
      (kind === "market" ? markets.data?.items : products.data?.items)?.find(
        (x) => x.id === id,
      ) || {},
      language,
    );
  const loadedDraft = useRef("");
  useEffect(() => {
    const requested = new URLSearchParams(where.search).get("market");
    if (requested) setMarket(requested);
  }, [where.search]);
  useEffect(() => {
    const id = new URLSearchParams(where.search).get("draft");
    if (!id) {
      loadedDraft.current = "";
      return;
    }
    if (loadedDraft.current === id) return;
    const draft = reports.find((r) => r.id === id && r.state === "DRAFT");
    if (draft) {
      loadedDraft.current = id;
      setMarket(String(draft.market_id));
      setDate(String(draft.observed_on));
      setEntries({
        [String(draft.product_id) + "|" + draft.price_type]: {
          id: draft.id,
          productId: draft.product_id,
          priceType: draft.price_type,
          priceBdtPerKg:
            draft.price_micro == null
              ? ""
              : String(Number(draft.price_micro) / 1000000),
          availability: draft.availability,
          sourceNote: draft.source_note,
          reason: draft.reason,
        },
      });
    }
  }, [where.search, reports]);
  useEffect(() => {
    setHistoryPage(0);
  }, [filter, reportFilters]);
  const key = (product: string, type: string) => product + "|" + type;
  const change = (
    product: string,
    type: string,
    field: string,
    value: unknown,
  ) => {
    setReview(false);
    setResult(undefined);
    setEntries((old) => ({
      ...old,
      [key(product, type)]: {
        ...old[key(product, type)],
        productId: product,
        priceType: type,
        [field]: value,
      },
    }));
  };
  const rows = Object.values(entries).filter(
    (r) =>
      String(r.priceBdtPerKg || "").trim() || r.availability === "UNAVAILABLE",
  );
  async function submit(publish: boolean) {
    const response = await command.run<Entity>(
      "/v5/reports/" + (publish ? "publish" : "draft"),
      { marketId: market, observedOn: observed, rows },
    );
    if (response) {
      setResult(response);
      const saved = (response.saved || []) as Entity[];
      setEntries((old) => {
        const next = { ...old };
        for (const row of saved) {
          const k = key(String(row.product_id), String(row.price_type));
          if (row.state === "DRAFT") next[k] = { ...next[k], id: row.id };
          else delete next[k];
        }
        return next;
      });
      setReview(false);
    }
  }
  const recent = (product: string, type: string) =>
    reports
      .filter(
        (r) =>
          r.market_id === market &&
          r.product_id === product &&
          r.price_type === type &&
          r.state === "PUBLISHED" &&
          String(r.observed_on) <= observed,
      )
      .sort((a, b) =>
        String(b.observed_on).localeCompare(String(a.observed_on)),
      )[0];
  const previous = (product: string, type: string) => {
    const row = previousRows.data?.find(
      (r) => r.productId === product && r.priceType === type,
    );
    return row
      ? {
          price: row.priceBdtPerKg,
          date: row.observedOn,
          source: t(String(row.provenance)),
        }
      : undefined;
  };
  const filteredReports = reports
    .filter((r) =>
      Object.entries(reportFilters).every(
        ([key, value]) =>
          !value ||
          (key === "origin"
            ? value === "DEMO"
              ? Number(r.demo_environment) === 1
              : true
            : String(r[key]) === value),
      ),
    )
    .filter((r) =>
      [
        name("product", r.product_id),
        name("market", r.market_id),
        r.state,
        r.observed_on,
        r.verification,
        r.price_type,
        String(
          people.data?.items.find((p) => p.id === r.submitted_by)
            ?.displayName || "",
        ),
      ]
        .join(" ")
        .toLowerCase()
        .includes(filter.toLowerCase()),
    );
  return (
    <>
      <PageHeading
        title={
          admin
            ? "Market Management"
            : String(user?.displayName || "") +
              " · " +
              t("Market Representative")
        }
        description="Reported observations are separate from generated demo prices."
      />
      <p role="status">
        {state.data?.demoEnvironment
          ? t("Demo reports remain demo data, even after administrator review.")
          : t(
              "Representative reports require review. They are not a live market feed.",
            )}
      </p>
      <div className="actions">
        <Link to="/">{t("Home")}</Link>
        <Link to="/my-markets">
          {t(admin ? "Market assignments" : "My Markets")}
        </Link>
        <Link to="/update-prices">{t("Update Prices")}</Link>
        <Link to="/market-history">{t("Update History")}</Link>
        {admin && (
          <>
            <Link to="/market-catalog">{t("Bilingual Catalog")}</Link>
            <Link to="/users">{t("Representatives")}</Link>
            {user?.role === "SYSTEM_ADMIN" && (
              <>
                <Link to="/products">{t("Products")}</Link>
                <Link to="/categories">{t("Categories")}</Link>
              </>
            )}
            {import.meta.env.VITE_STOCKPILOT_MOBILE !== "true" && (
              <Link to="/market">
                {t("Historical observations and CSV import")}
              </Link>
            )}
          </>
        )}
        <Link to="/prices">{t("Market Prices")}</Link>
      </div>
      <ErrorPanel
        error={
          state.error ||
          markets.error ||
          products.error ||
          previousRows.error ||
          command.error
        }
      />
      {admin && !editing && !myMarkets && !history && (
        <>
          <div className="stats-grid">
            {[
              ["Total markets", "totalMarkets"],
              ["Active representatives", "activeRepresentatives"],
              ["Markets updated today", "updatedMarkets"],
              ["Markets awaiting updates", "awaitingMarkets"],
              ["Pending corrections", "pendingCorrections"],
            ].map(([title, key]) => (
              <Stat
                key={key}
                note=""
                title={title}
                value={String(state.data?.[key] ?? 0)}
              />
            ))}
          </div>
          <div className="v6-tasks">
            {[
              ["/update-prices", "Update Today's Prices"],
              ["/market-catalog", "Manage Markets"],
              ["/users", "Manage Representatives"],
              ["/market-management", "Review Price Corrections"],
            ].map(([to, label]) => (
              <Link className="card" key={to} to={to}>
                {t(label)}
              </Link>
            ))}
          </div>
        </>
      )}
      {!admin && !editing && !myMarkets && !history && (
        <div className="stats-grid">
          <Stat note="" title="Assigned markets" value={choices.length} />
          <Stat
            note=""
            title="Products updated today"
            value={String(state.data?.updatedProducts || 0)}
          />
          <Stat
            note=""
            title="Price entries remaining today"
            value={String(state.data?.remainingEntries || 0)}
          />
          <Link className="button" to="/update-prices">
            {t("Update Today's Prices")}
          </Link>
        </div>
      )}
      {myMarkets && (
        <details open={myMarkets}>
          <summary>{t("Markets")}</summary>
          <div className="grid">
            {choices.map((m) => (
              <Card
                translateTitle={false}
                key={m.id}
                title={displayName(m, language)}
              >
                <p>
                  {String(
                    language === "bn"
                      ? m.regionBn || m.regionEn || m.district || ""
                      : m.regionEn || m.district || "",
                  )}
                </p>
                <Link to={"/update-prices?market=" + m.id}>
                  {t("Update Prices")}
                </Link>
              </Card>
            ))}
          </div>
        </details>
      )}
      {(editing || (admin && where.pathname.includes("my-markets"))) && (
        <Card title={!editing ? "Market assignments" : "Enter observed prices"}>
          <div className="form-grid">
            <label className="field">
              {t("Market")}
              <select
                value={market}
                onChange={(e) => {
                  setMarket(e.target.value);
                  setEntries({});
                  setResult(undefined);
                }}
              >
                <option value="">{t("Choose market")}</option>
                {choices.map((m) => (
                  <option value={m.id} key={m.id}>
                    {displayName(m, language)}
                  </option>
                ))}
              </select>
            </label>
            {!editing ? (
              <>
                <label className="field">
                  {t("Market Representative")}
                  <select
                    value={representative}
                    onChange={(e) => setRepresentative(e.target.value)}
                  >
                    <option value="">{t("Choose person")}</option>
                    {people.data?.items.map((p) => (
                      <option value={p.id} key={p.id}>
                        {String(p.displayName)} · {String(p.email)}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  <input
                    type="checkbox"
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                  />
                  {t("Active assignment")}
                </label>
                <Button
                  disabled={!market || !representative || command.pending}
                  onClick={() =>
                    void command.run("/v5/assignments", {
                      marketId: market,
                      representativeId: representative,
                      active,
                    })
                  }
                >
                  {t("Save assignment")}
                </Button>
                <ul>
                  {assignments.map((a) => (
                    <li key={String(a.market_id) + a.representative_id}>
                      {name("market", a.market_id)} ·{" "}
                      {String(
                        people.data?.items.find(
                          (p) => p.id === a.representative_id,
                        )?.displayName || t("Representative"),
                      )}{" "}
                      · {Number(a.active) === 1 ? t("Active") : t("Inactive")}
                    </li>
                  ))}
                </ul>
              </>
            ) : (
              <>
                <label className="field">
                  {t("Observation date")}
                  <input
                    type="date"
                    value={observed}
                    max={today()}
                    onChange={(e) => {
                      setDate(e.target.value);
                      setEntries({});
                    }}
                  />
                </label>
                <label className="field">
                  {t("Reporting status")}
                  <select
                    value={updated}
                    onChange={(e) => setUpdated(e.target.value)}
                  >
                    {["ALL", "UPDATED", "PENDING"].map((v) => (
                      <option key={v}>{v}</option>
                    ))}
                  </select>
                </label>
                <label className="field">
                  {t("Search products")}
                  <input
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                  />
                </label>
              </>
            )}
          </div>
        </Card>
      )}
      {editing && market && (
        <>
          {!review ? (
            <div className="v5-entry-grid">
              {products.data?.items
                .filter(
                  (p) =>
                    p.active !== false &&
                    (updated === "ALL" ||
                      (updated === "UPDATED") ===
                        reports.some(
                          (r) =>
                            r.product_id === p.id &&
                            r.market_id === market &&
                            r.observed_on === observed &&
                            r.state === "PUBLISHED",
                        )) &&
                    (!search ||
                      [p.nameEn, p.nameBn]
                        .join(" ")
                        .toLowerCase()
                        .includes(search.toLowerCase())),
                )
                .map((p) => (
                  <Card
                    translateTitle={false}
                    key={p.id}
                    title={displayName(p, language)}
                  >
                    {["WHOLESALE", "RETAIL"].map((type) => {
                      const row = entries[key(String(p.id), type)] || {},
                        last = recent(String(p.id), type),
                        prior = previous(String(p.id), type);
                      return (
                        <fieldset key={type}>
                          <legend>
                            {t(type === "WHOLESALE" ? "Wholesale" : "Retail")} ·
                            BDT/kg
                          </legend>
                          {prior && (
                            <small>
                              {t("Previous report")}: {amount(prior.price)} ·{" "}
                              {date(prior.date)} · {prior.source}
                            </small>
                          )}
                          <label className="field">
                            {t("Price")}
                            <input
                              type="number"
                              min="0.000001"
                              step="0.000001"
                              disabled={row.availability === "UNAVAILABLE"}
                              value={String(row.priceBdtPerKg || "")}
                              onChange={(e) =>
                                change(
                                  String(p.id),
                                  type,
                                  "priceBdtPerKg",
                                  e.target.value,
                                )
                              }
                            />
                          </label>
                          <label>
                            <input
                              type="checkbox"
                              checked={row.availability === "UNAVAILABLE"}
                              onChange={(e) =>
                                change(
                                  String(p.id),
                                  type,
                                  "availability",
                                  e.target.checked
                                    ? "UNAVAILABLE"
                                    : "AVAILABLE",
                                )
                              }
                            />
                            {t("Unavailable today")}
                          </label>
                          <label className="field">
                            {t("Source note")}
                            <input
                              maxLength={500}
                              value={String(row.sourceNote || "")}
                              onChange={(e) =>
                                change(
                                  String(p.id),
                                  type,
                                  "sourceNote",
                                  e.target.value,
                                )
                              }
                            />
                          </label>
                          <label className="field">
                            {t("Explanation / correction reason")}
                            <input
                              maxLength={500}
                              value={String(row.reason || "")}
                              onChange={(e) =>
                                change(
                                  String(p.id),
                                  type,
                                  "reason",
                                  e.target.value,
                                )
                              }
                            />
                          </label>
                          <label>
                            <input
                              type="checkbox"
                              checked={row.confirmedAnomaly === true}
                              onChange={(e) =>
                                change(
                                  String(p.id),
                                  type,
                                  "confirmedAnomaly",
                                  e.target.checked,
                                )
                              }
                            />
                            {t(
                              "I checked an unusual price or retail below wholesale",
                            )}
                          </label>
                          {last?.observed_on === observed && (
                            <Button
                              variant="secondary"
                              onClick={() =>
                                change(
                                  String(p.id),
                                  type,
                                  "corrects",
                                  last.observation_id,
                                )
                              }
                            >
                              {t("Request correction")}
                            </Button>
                          )}
                          {!!row.corrects && (
                            <small>
                              {t("Correction requires administrator review")}
                            </small>
                          )}
                        </fieldset>
                      );
                    })}
                  </Card>
                ))}
            </div>
          ) : (
            <Card title="Review before publishing">
              <p>
                {name("market", market)} · {date(observed)}
              </p>
              {rows.map((r) => (
                <p key={key(String(r.productId), String(r.priceType))}>
                  {name("product", r.productId)} · {t(String(r.priceType))} ·{" "}
                  {r.availability === "UNAVAILABLE"
                    ? t("Unavailable today")
                    : String(r.priceBdtPerKg) + " BDT/kg"}
                </p>
              ))}
              <Button
                disabled={command.pending}
                onClick={() => void submit(true)}
              >
                {t("Publish reports")}
              </Button>
              <Button variant="secondary" onClick={() => setReview(false)}>
                {t("Back")}
              </Button>
            </Card>
          )}
          <div className="actions">
            <Button
              variant="secondary"
              disabled={!market || !rows.length || command.pending}
              onClick={() => void submit(false)}
            >
              {t("Save draft")}
            </Button>
            <Button
              disabled={!market || !rows.length || command.pending}
              onClick={() => setReview(true)}
            >
              {t("Review entered prices")}
            </Button>
          </div>
          {result && (
            <Card title="Submission result">
              <p>
                {t("Saved entries")}:{" "}
                {((result.saved || []) as Entity[]).length}
              </p>
              {((result.errors || []) as Entity[]).map((r) => (
                <p role="alert" key={String(r.row)}>
                  {t("Entry")} {Number(r.row) + 1}: {t(marketEntryMessage(String(r.message)))}
                </p>
              ))}
              <p>
                {t(
                  "Successful rows were saved. Correct any remaining rows before resubmitting.",
                )}
              </p>
              <Link to="/prices?source=ACTUAL">
                {t("View reported prices")}
              </Link>
            </Card>
          )}
        </>
      )}
      {(history || editing || (!myMarkets && !admin)) && (
        <Card title="Update History">
          <label className="field">
            {t("Search history")}
            <input value={filter} onChange={(e) => setFilter(e.target.value)} />
          </label>
          <details>
            <summary>{t("Filter reports")}</summary>
            <div className="form-grid">
              {[
                {
                  key: "market_id",
                  label: "Market",
                  values: (markets.data?.items || []).map((r) => [
                    String(r.id),
                    displayName(r, language),
                  ]),
                },
                {
                  key: "product_id",
                  label: "Product",
                  values: (products.data?.items || []).map((r) => [
                    String(r.id),
                    displayName(r, language),
                  ]),
                },
                {
                  key: "price_type",
                  label: "Price type",
                  values: ["WHOLESALE", "RETAIL"].map((v) => [v, t(v)]),
                },
                {
                  key: "verification",
                  label: "Verification",
                  values: ["UNREVIEWED", "VERIFIED", "REJECTED"].map((v) => [
                    v,
                    t(v),
                  ]),
                },
                {
                  key: "state",
                  label: "Reporting status",
                  values: [
                    "DRAFT",
                    "PUBLISHED",
                    "CONFLICT",
                    "SUPERSEDED",
                    "REJECTED",
                  ].map((v) => [v, t(v)]),
                },
                {
                  key: "origin",
                  label: "Data origin",
                  values: [
                    ["DEMO", t("Demo Mode")],
                    ["REPORTED", t("REPORTED")],
                  ],
                },
                ...(admin
                  ? [
                      {
                        key: "submitted_by",
                        label: "Market Representative",
                        values: (people.data?.items || []).map((r) => [
                          String(r.id),
                          String(r.displayName),
                        ]),
                      },
                    ]
                  : []),
              ].map((field) => (
                <label className="field" key={field.key}>
                  {t(field.label)}
                  <select
                    value={reportFilters[field.key] || ""}
                    onChange={(e) =>
                      setReportFilters((old) => ({
                        ...old,
                        [field.key]: e.target.value,
                      }))
                    }
                  >
                    <option value="">{t("All")}</option>
                    {field.values.map(([value, label]) => (
                      <option key={value} value={value}>
                        {label}
                      </option>
                    ))}
                  </select>
                </label>
              ))}
              <label className="field">
                {t("Observation date")}
                <input
                  type="date"
                  value={reportFilters.observed_on || ""}
                  onChange={(e) =>
                    setReportFilters((old) => ({
                      ...old,
                      observed_on: e.target.value,
                    }))
                  }
                />
              </label>
            </div>
          </details>
          <p>{t("Latest 1000 reports; previous events remain retained.")}</p>
          {filteredReports
            .slice(
              history ? historyPage * 20 : 0,
              history ? (historyPage + 1) * 20 : 5,
            )
            .map((r) => (
              <div className="v5-history" key={r.id}>
                <strong>
                  {name("product", r.product_id)} ·{" "}
                  {name("market", r.market_id)}
                </strong>
                <p>
                  {date(r.observed_on)} · {t(String(r.price_type))} ·{" "}
                  {r.price_micro == null
                    ? t("Unavailable today")
                    : amount(Number(r.price_micro) / 1000000) + " BDT/kg"}
                </p>
                <p>
                  {t(String(r.state))} · {t(String(r.verification))} ·{" "}
                  {Number(r.demo_environment) === 1
                    ? t("Demo Mode")
                    : t("REPORTED")}
                </p>
                <small>
                  {String(r.source_note || "")} · {String(r.reason || "")} ·{" "}
                  {date(r.submitted_at)}
                </small>
                <div className="actions">
                  {r.state === "DRAFT" && (
                    <Button
                      variant="secondary"
                      onClick={() =>
                        navigate(
                          "/update-prices?market=" +
                            r.market_id +
                            "&draft=" +
                            r.id,
                        )
                      }
                    >
                      {t("Load draft")}
                    </Button>
                  )}
                  {admin &&
                    ["DRAFT", "PUBLISHED", "CONFLICT"].includes(
                      String(r.state),
                    ) &&
                    ["VERIFY", "REJECT"].map((action) => (
                      <Button
                        key={action}
                        variant="secondary"
                        disabled={command.pending}
                        onClick={() => {
                          const reason = window.prompt(t("Review reason"));
                          if (reason)
                            void command.run("/v5/review/" + r.id, {
                              action,
                              reason,
                            });
                        }}
                      >
                        {t(action)}
                      </Button>
                    ))}
                  <Button
                    variant="secondary"
                    onClick={async () => {
                      setAudit(await api<Entity[]>("/v5/history/" + r.id));
                    }}
                  >
                    {t("Audit history")}
                  </Button>
                </div>
              </div>
            ))}
          {history && (
            <div className="actions">
              <Button
                variant="secondary"
                disabled={historyPage === 0}
                onClick={() => setHistoryPage((v) => v - 1)}
              >
                {t("Previous")}
              </Button>
              <span>{historyPage + 1}</span>
              <Button
                variant="secondary"
                disabled={(historyPage + 1) * 20 >= filteredReports.length}
                onClick={() => setHistoryPage((v) => v + 1)}
              >
                {t("Next")}
              </Button>
            </div>
          )}
          {audit && (
            <div role="status">
              {audit.map((a) => (
                <p key={String(a.id)}>
                  {t(String(a.action))} · {date(a.at)} ·{" "}
                  {String(a.details || "")}
                </p>
              ))}
            </div>
          )}
        </Card>
      )}
      {!choices.length && !state.isLoading && (
        <p>{t("No active market assignment. Contact your administrator.")}</p>
      )}
    </>
  );
}
export function BilingualCatalog() {
  const { language, t } = useLocale(),
    { user } = useSession(),
    command = useCommand();
  const [kind, setKind] = useState("markets"),
    [selected, setSelected] = useState(""),
    [en, setEn] = useState(""),
    [bn, setBn] = useState(""),
    [regionEn, setRegionEn] = useState(""),
    [regionBn, setRegionBn] = useState(""),
    [active, setActive] = useState(true);
  const catalog = useApi<Page<Entity>>("/v5/catalog/" + kind + "?size=100");
  return (
    <>
      <PageHeading
        title="Bilingual Catalog"
        description="Maintain English and Bangla display names without changing record IDs."
      />
      <label className="field">
        {t("Catalogue")}
        <select
          value={kind}
          onChange={(e) => {
            setKind(e.target.value);
            setSelected("");
          }}
        >
          {(user?.role === "MARKET_ADMIN"
            ? ["markets"]
            : ["markets", "products", "product-categories"]
          ).map((k) => (
            <option key={k}>{k}</option>
          ))}
        </select>
      </label>
      <label className="field">
        {t("Record")}
        <select
          value={selected}
          onChange={(e) => {
            const row = catalog.data?.items.find(
              (r) => r.id === e.target.value,
            );
            setSelected(e.target.value);
            setEn(String(row?.nameEn || ""));
            setBn(String(row?.nameBn || ""));
            setRegionEn(String(row?.regionEn || row?.district || ""));
            setRegionBn(String(row?.regionBn || ""));
            setActive(row?.active !== false);
          }}
        >
          <option value="">{t("New record / choose record")}</option>
          {catalog.data?.items.map((r) => (
            <option key={r.id} value={r.id}>
              {displayName(r, language)}
            </option>
          ))}
        </select>
      </label>
      <Card title="Names and region">
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            const saved = await command.run<Entity>(
              "/v5/catalog/" + kind + (selected ? "/" + selected : ""),
              {
                metadataOnly: true,
                nameEn: en,
                nameBn: bn,
                regionEn,
                regionBn,
                active,
                district: regionEn,
                location: regionEn,
              },
            );
            if (saved) setSelected(String(saved.id));
          }}
        >
          <label className="field">
            English
            <input
              required
              maxLength={254}
              value={en}
              onChange={(e) => setEn(e.target.value)}
            />
          </label>
          <label className="field">
            বাংলা
            <input
              maxLength={254}
              value={bn}
              onChange={(e) => setBn(e.target.value)}
            />
          </label>
          {kind === "markets" && (
            <>
              <label className="field">
                Region (English)
                <input
                  required={!selected}
                  maxLength={120}
                  value={regionEn}
                  onChange={(e) => setRegionEn(e.target.value)}
                />
              </label>
              <label className="field">
                অঞ্চল (বাংলা)
                <input
                  value={regionBn}
                  onChange={(e) => setRegionBn(e.target.value)}
                />
              </label>
            </>
          )}
          <label>
            <input
              type="checkbox"
              checked={active}
              onChange={(e) => setActive(e.target.checked)}
            />
            {t("Active")}
          </label>
          <Button
            disabled={(!selected && kind !== "markets") || command.pending}
          >
            {t("Save")}
          </Button>
        </form>
        <ErrorPanel error={command.error || catalog.error} />
      </Card>
    </>
  );
}

function editingPath(path: string) {
  return path.includes("update-prices");
}
