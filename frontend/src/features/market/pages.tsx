import { useDemo } from "@/features/demo/demo";
import { useRef, useState, useEffect } from "react";
import { useApi } from "@/hooks/data";
import { api, params, rows } from "@/api/client";
import { useSession, finance } from "@/features/auth/session";
import {
  ActionForm,
  Fields,
  Reference,
  field,
  decimal,
  reference,
  select,
  type Field,
} from "@/components/forms";
import {
  PageHeading,
  Card,
  DataTable,
  Details,
  Empty,
  ErrorPanel,
  Loading,
  Pager,
  Badge,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { Chart } from "@/components/charts";
import { today } from "@/utils/format";
import { useQueryClient } from "@tanstack/react-query";
import type { Entity } from "@/types/api";
export const seriesFields = [
  reference("productId", "/products"),
  reference("marketId", "/markets"),
  select("priceType", ["WHOLESALE", "RETAIL"], { initial: "WHOLESALE" }),
  select("provenance", ["ACTUAL", "SIMULATED"], { initial: "ACTUAL" }),
];
export const forecastFields: Field[] = [
  ...seriesFields,
  select("algorithm", [
    "SIMPLE_MOVING_AVERAGE",
    "WEIGHTED_MOVING_AVERAGE",
    "LINEAR_REGRESSION",
  ]),
  field("cutoff", { type: "date", initial: today() }),
  field("windowDays", { type: "integer", initial: 30, min: 3, max: 365 }),
  field("horizonDays", {
    type: "integer",
    initial: 7,
    min: 7,
    max: 30,
    hint: "Supported horizons are 7, 14 or 30 days. Java checks data sufficiency.",
  }),
  decimal("maximumRatio", {
    initial: "4",
    hint: "Explicit numerical plausibility guard, not validated market limits.",
  }),
];
export const projectionFields: Field[] = [
  reference("forecastId", "/forecasts", {
    hint: "Choose a saved price estimate from forecast history.",
  }),
  decimal("transportBdt", { required: false }),
  decimal("handlingBdt", { required: false }),
  decimal("otherCostBdt", { required: false }),
  field("maxQualityAgeHours", {
    type: "integer",
    min: 1,
    max: 168,
    initial: 24,
  }),
  field("maxMarketAgeDays", { type: "integer", min: 0, max: 30, initial: 1 }),
];
export function MarketFilters({
  onApply,
}: {
  onApply: (v: Record<string, unknown>) => void;
}) {
  const demo = useDemo();
  const fields = [
    ...seriesFields,
    field("from", { type: "date" }),
    field("to", { type: "date", initial: today() }),
  ];
  const [v, set] = useState<Record<string, unknown>>({
    priceType: "WHOLESALE",
    provenance: "ACTUAL",
    to: today(),
  });
  useEffect(() => {
    if (demo.data?.enabled) {
      const scenario = demo.data.scenarios?.[0];
      const defaults = {
        priceType: "WHOLESALE",
        provenance: "SIMULATED",
        productId: scenario?.productId || "",
        marketId: scenario?.marketId || "",
        from: new Date(Date.parse(today() + "T00:00:00Z") - 179 * 86400000)
          .toISOString()
          .slice(0, 10),
        to: today(),
      };
      set(defaults);
      onApply(defaults);
    }
  }, [demo.data?.enabled]);
  return (
    <Card title="Observation series">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          onApply(v);
        }}
      >
        <Fields fields={fields} value={v} setValue={set} />
        <Button type="submit">Load market series</Button>
      </form>
    </Card>
  );
}
function CsvUpload() {
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  const [result, setResult] = useState<Entity>();
  const [confirmed, setConfirmed] = useState(false);
  const key = useRef(crypto.randomUUID());
  const lock = useRef(false);
  const client = useQueryClient();
  async function upload() {
    if (!file || lock.current) return;
    lock.current = true;
    setBusy(true);
    setError(undefined);
    try {
      if (file.size > 1048576) throw new Error("CSV exceeds 1 MiB.");
      const body = new FormData();
      body.set("file", file);
      const data = await api("/market-prices/import", {
        method: "POST",
        body,
        key: key.current,
      });
      setResult(data);
      await client.invalidateQueries({ queryKey: ["api"] });
    } catch (e) {
      setError(e);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  return (
    <Card title="Historical CSV import">
      <p className="muted">
        UTF-8, ten unquoted columns, at most 1 MiB / 1,000 rows. Actual records
        require source attestation. No fabricated dataset is supplied.
      </p>
      <code className="csv-header">
        productId,marketId,observedOn,priceBdt,unit,priceType,provenance,source,sourceReference,verified
      </code>
      <label>
        CSV file
        <input
          type="file"
          accept=".csv,text/csv"
          disabled={busy}
          onChange={(e) => {
            setFile(e.target.files?.[0] || null);
            setResult(undefined);
            setConfirmed(false);
            key.current = crypto.randomUUID();
          }}
        />
      </label>
      <label className="checkbox">
        <input
          type="checkbox"
          checked={confirmed}
          onChange={(e) => setConfirmed(e.target.checked)}
        />
        I confirm the provenance and verification attestations in this upload.
      </label>
      <Button
        disabled={!file || !confirmed || busy || !!result}
        onClick={() => void upload()}
      >
        {busy ? "Importing…" : "Import observations"}
      </Button>
      <ErrorPanel error={error} />
      {result && (
        <>
          <div className="stats compact">
            <div>
              <small>Accepted</small>
              <strong>{String(result.accepted)}</strong>
            </div>
            <div>
              <small>Rejected</small>
              <strong>{String(result.rejected)}</strong>
            </div>
          </div>
          <DataTable
            data={
              Array.isArray(result.errors) ? (result.errors as Entity[]) : []
            }
            columns={[{ key: "row_number" }, { key: "reason" }]}
          />
          <Details data={result} omit={["errors"]} />
        </>
      )}
    </Card>
  );
}
export function MarketPage() {
  const { user } = useSession();
  const admin = ["SYSTEM_ADMIN","MARKET_ADMIN"].includes(user?.role || "");
  const [filter, setFilter] = useState<Record<string, unknown> | null>(null);
  const [page, setPage] = useState(0);
  const q = useApi<Entity>(
    filter ? "/market-analysis" + params(filter) : "",
    !!filter,
  );
  const observations = useApi<Entity[]>(
    filter ? "/market-prices" + params({ ...filter, page, size: 20 }) : "",
    !!filter,
  );
  const [record, setRecord] = useState<Entity | null>(null);
  const locations = useApi<Entity[]>("/markets?size=100");
  return (
    <>
      <PageHeading
        title="Market"
        description="Observed market evidence, clearly separated from simulated records and calculated forecasts."
        action={
          admin && (
            <ActionForm
              title="Create market location"
              path="/markets"
              fields={[field("name"), field("location"), field("district")]}
            />
          )
        }
      />
      <MarketFilters
        onApply={(v) => {
          setFilter(v);
          setPage(0);
        }}
      />
      {filter && (
        <>
          <div className="data-context">
            <Badge value={filter.provenance} />
            <Badge value={filter.priceType} />
            <span>
              BDT / kg · Observations through {String(filter.to)} · Not a live
              feed
            </span>
          </div>
          <ErrorPanel error={q.error} />
          {q.isLoading ? (
            <Loading />
          ) : (
            q.data && (
              <>
                <Chart
                  title="Observed market price · BDT/kg"
                  data={
                    Array.isArray(q.data.series)
                      ? (q.data.series as Entity[])
                      : []
                  }
                  x="observed_on"
                  series={["priceBdtPerKg"]}
                  kind="area"
                  note="Only returned observation dates are shown. Missing observations are not fabricated."
                />
                <Card title="Descriptive market analysis">
                  <Details data={q.data.analysis as Entity} />
                </Card>
              </>
            )
          )}
          <Card title="Observation history">
            <ErrorPanel error={observations.error} />
            <DataTable
              data={observations.data || []}
              columns={[
                "observed_on",
                "priceBdtPerKg",
                "price_type",
                "provenance",
                "source",
                "status",
              ].map((key) => ({ key }))}
              onSelect={setRecord}
            />
            <Pager data={observations.data} page={page} onPage={setPage} />
            {record && (
              <div className="selected-record">
                <Details data={record} />
                {admin && record.status === "ACTIVE" && (
                  <ActionForm
                    title="Retract observation"
                    path={`/market-prices/${record.id}/retract`}
                    fields={[field("reason")]}
                    confirmation="Retain the original observation as retracted. Forecast history is not overwritten."
                  />
                )}
              </div>
            )}
          </Card>
        </>
      )}
      {admin && (
        <>
          <Card title="Verified manual observation">
            <ActionForm
              title="Add market observation"
              path="/market-prices"
              fields={[
                ...seriesFields,
                field("observedOn", { type: "date" }),
                decimal("priceBdt"),
                select("unit", ["KG", "GRAM", "TONNE"]),
                field("source"),
                field("sourceReference"),
                field("verified", {
                  type: "boolean",
                  hint: "Actual observations require true: manual source attestation, not independent verification.",
                }),
              ]}
            />
          </Card>
          {import.meta.env.VITE_STOCKPILOT_MOBILE !== "true" && <CsvUpload />}
        </>
      )}
      <Card title="Market locations">
        <DataTable
          data={locations.data || []}
          columns={["name", "location", "district"].map((key) => ({ key }))}
        />
        <ErrorPanel error={locations.error} />
      </Card>
    </>
  );
}
export function ForecastingPage() {
  const demo = useDemo();
  const { user } = useSession();
  const [filter, setFilter] = useState<Record<string, unknown> | null>(null);
  const [page, setPage] = useState(0);
  const history = useApi<Entity[]>(
    filter
      ? "/forecasts" +
          params({
            productId: filter.productId,
            marketId: filter.marketId,
            priceType: filter.priceType,
            provenance: filter.provenance,
            page,
            size: 20,
          })
      : "",
    !!filter,
  );
  const observations = useApi<Entity>(
    filter ? "/market-analysis" + params(filter) : "",
    !!filter,
  );
  const [generated, setGenerated] = useState<Entity>();
  const [projection, setProjection] = useState<Entity>();
  const [batch, setBatch] = useState("");
  const [metrics, setMetrics] = useState<Entity>();
  const series: Entity[] = [
    ...(Array.isArray(observations.data?.series)
      ? (observations.data.series as Entity[]).map((r) => ({
          date: r.observed_on,
          observed: r.priceBdtPerKg,
        }))
      : []),
    ...(history.data || []).map((r) => ({
      date: r.target_on,
      forecast: r.predictedPriceBdtPerKg,
    })),
  ].sort((a, b) => String(a.date).localeCompare(String(b.date)));
  return (
    <>
      <PageHeading
        title="Forecasting"
        description="Java-generated price estimates with explicit data windows and numerical assumptions. No guaranteed outcomes."
        action={
          <ActionForm
            title="Generate forecast"
            path="/forecasts"
            key={demo.data?.enabled ? "demo" : "normal"}
            fields={forecastFields.map((f) =>
              demo.data?.enabled
                ? {
                    ...f,
                    initial:
                      f.name === "provenance"
                        ? "SIMULATED"
                        : f.name === "productId"
                          ? demo.data.scenarios?.[0]?.productId
                          : f.name === "marketId"
                            ? demo.data.scenarios?.[0]?.marketId
                            : f.initial,
                  }
                : f,
            )}
            onDone={setGenerated}
            confirmation="Generate and preserve a calculated forecast from existing observations. This does not collect live prices."
          />
        }
      />
      <MarketFilters
        onApply={(v) => {
          setFilter(v);
          setPage(0);
        }}
      />
      {generated && (
        <Card title="Forecast result">
          <Details data={generated} />
        </Card>
      )}
      {filter && (
        <>
          <Chart
            title="Observations and forecast targets · BDT/kg"
            data={series}
            x="date"
            series={["observed", "forecast"]}
            note="Solid observation series and dashed forecast markers; no interpolated prices. Multiple forecast records may share a target date."
          />
          <Card title="Forecast history">
            <ErrorPanel error={history.error} />
            <DataTable
              data={history.data || []}
              columns={[
                "algorithm",
                "cutoff_on",
                "target_on",
                "predictedPriceBdtPerKg",
                "provenance",
                "evaluation_status",
                "id",
              ].map((key) => ({ key }))}
              onSelect={setGenerated}
            />
            <Pager data={history.data} page={page} onPage={setPage} />
          </Card>
        </>
      )}
      {finance(user!.role) && (
        <Card title="Inventory-aware profit projection">
          <label>
            Eligible inventory batch
            <Reference path="/batches" value={batch} onChange={setBatch} />
          </label>
          {batch && (
            <ActionForm
              key={String(generated?.id || batch)}
              title="Compare potential outcomes"
              path={`/batches/${batch}/profit-projection`}
              fields={projectionFields.map((f) =>
                f.name === "forecastId"
                  ? field("forecastId", {
                      initial: generated?.id,
                      hint: "Choose a saved price estimate.",
                    })
                  : f,
              )}
              onDone={setProjection}
              confirmation="Read-only comparison. Enter explicit applicable expenses, or leave unknown expenses empty for an incomplete-analysis result."
            />
          )}
          {projection && (
            <>
              <Details data={projection} />
              {projection.currentSale && projection.futureSale && (
                <Chart
                  title="Estimated current and future outcomes · BDT"
                  data={[
                    { name: "Current", ...(projection.currentSale as Entity) },
                    { name: "Future", ...(projection.futureSale as Entity) },
                  ]}
                  x="name"
                  series={[
                    "revenueBdt",
                    "storageCostBdt",
                    "potentialProfitBdt",
                  ]}
                  kind="bar"
                />
              )}
            </>
          )}
        </Card>
      )}
      {["SYSTEM_ADMIN","MARKET_ADMIN"].includes(user?.role || "") && (
        <Card title="Chronological forecast evaluation">
          <p>
            Runs only on explicit confirmation. Metrics are not historical
            issuance accuracy or a guarantee.
          </p>
          {!!filter?.from && (
            <ActionForm
              title="Evaluate selected algorithm"
              path={"/forecast-evaluations" + params({ from: filter?.from })}
              key={demo.data?.enabled ? "demo" : "normal"}
              fields={forecastFields.map((f) =>
                demo.data?.enabled
                  ? {
                      ...f,
                      initial:
                        f.name === "provenance"
                          ? "SIMULATED"
                          : f.name === "productId"
                            ? demo.data.scenarios?.[0]?.productId
                            : f.name === "marketId"
                              ? demo.data.scenarios?.[0]?.marketId
                              : f.initial,
                    }
                  : f,
              )}
              onDone={setMetrics}
            />
          )}{" "}
          {!filter?.from && (
            <p className="notice">
              Load a historical series first to supply the required evaluation
              from-date.
            </p>
          )}
          {metrics && <Details data={metrics} />}
        </Card>
      )}
    </>
  );
}
