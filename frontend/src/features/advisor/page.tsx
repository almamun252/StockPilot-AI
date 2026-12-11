import { useDemo } from "@/features/demo/demo";
import { useSession } from "@/features/auth/session";
import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { params } from "@/api/client";
import {
  Reference,
  ActionForm,
  field,
  decimal,
  select,
} from "@/components/forms";
import {
  PageHeading,
  Card,
  Badge,
  Details,
  ErrorPanel,
  Empty,
  DataTable,
} from "@/components/common";
import { Chart } from "@/components/charts";
import { useLocale } from "@/i18n/provider";
import type { Entity, Recommendation } from "@/types/api";
export function AdviceCard({ data }: { data: Recommendation }) {
  const { t } = useLocale();
  const scenarios = Object.entries(data.financialScenarios || {})
    .filter(
      ([key, v]) => key !== "NO_SALE" && v.potentialProfitBdt !== undefined,
    )
    .map(([name, v]) => ({ name, ...v }));
  return (
    <Card title="Market advisor recommendation" className="advice-card">
      <div className="advice-meta">
        <Badge value={data.origin} />
        <Badge value={data.provider_status} />
        <Badge value={data.isCurrent ? "CURRENT" : "STALE"} />
      </div>
      <h2 className="recommendation-action">{t(data.action)}</h2>
      <p className="advice-explanation">{data.explanation}</p>
      <Details
        data={data}
        omit={[
          "financialScenarios",
          "explanation",
          "action",
          "origin",
          "provider_status",
          "isCurrent",
        ]}
      />
      {scenarios.length > 0 && (
        <Chart
          title="Java-calculated potential outcomes · BDT"
          data={scenarios}
          x="name"
          series={["revenueBdt", "storageCostBdt", "potentialProfitBdt"]}
          kind="bar"
        />
      )}
      <p className="notice">
        Advisory only. No sale, withdrawal or payment is executed. Estimates
        remain separate from actual realized profit.
      </p>
    </Card>
  );
}
export function AdvisorPage() {
  const demo = useDemo();
  const { user } = useSession();
  const { language } = useLocale();
  const [batch, setBatch] = useState("");
  const [market, setMarket] = useState("");
  const [priceType, setType] = useState("WHOLESALE");
  const [selected, setSelected] = useState<string[]>([]);
  const [focused, setFocused] = useState<string>("");
  useEffect(() => {
    if (demo.data?.enabled) {
      const scenario = demo.data.scenarios?.find(
        (s) => s.ownerEmail === user?.email,
      );
      if (scenario) {
        setBatch(scenario.batchId);
        setMarket(scenario.marketId);
        setSelected([scenario.forecastId]);
      }
    }
  }, [demo.data?.enabled, user?.email]);
  const personal = useApi<Entity>("/me/ai-settings");
  const availability = useApi<Entity>("/ai/availability");
  const b = useApi<Entity>(batch ? `/batches/${batch}` : "", !!batch);
  const forecasts = useApi<Entity[]>(
    batch && market && b.data?.productId
      ? "/forecasts" +
          params({
            productId: b.data.productId,
            marketId: market,
            priceType,
            provenance: demo.data?.enabled ? "SIMULATED" : "ACTUAL",
            size: 100,
          })
      : "",
    !!(batch && market && b.data?.productId),
  );
  const latest = useApi<Recommendation>(
    batch ? `/batches/${batch}/recommendations/latest` : "",
    !!batch,
  );
  const [page, setPage] = useState(0);
  const history = useApi<Entity[]>(
    batch
      ? `/batches/${batch}/recommendations` + params({ page, size: 20 })
      : "",
    !!batch,
  );
  const detail = useApi<Recommendation>(
    focused ? `/recommendations/${focused}` : "",
    !!focused,
  );
  const context = useApi<Entity>(
    focused ? `/recommendations/${focused}/context` : "",
    !!focused,
  );
  return (
    <>
      <PageHeading
        title="AI Advisor"
        description="Evidence first. Compare supported outcomes, inspect the reasoning, and stay in control."
      />
      <div className="advisor-banner">
        <span className="advisor-orbit">✦</span>
        <div>
          <h2>Your next move, with context.</h2>
          <p>
            Gemini may select among validated scenarios. Local rules remain
            available when AI is disabled or unavailable.
          </p>
        </div>
        <Badge value={availability.data?.status || "UNKNOWN"} />
      </div>
      <ErrorPanel error={availability.error} />
      {personal.data?.configured === false && (
        <p className="notice">
          <Link className="text-link" to="/settings/ai">
            Configure your personal Gemini key →
          </Link>{" "}
          Local recommendations remain available without a key.
        </p>
      )}
      <Card title="Build analysis context">
        <div className="form-grid">
          <label>
            Inventory batch
            <Reference
              path="/batches"
              value={batch}
              onChange={(v) => {
                setBatch(v);
                setSelected([]);
                setFocused("");
                setPage(0);
              }}
            />
          </label>
          <label>
            Market
            <Reference
              path="/markets"
              value={market}
              onChange={(v) => {
                setMarket(v);
                setSelected([]);
              }}
            />
          </label>
          <label>
            Price type
            <select
              value={priceType}
              onChange={(e) => {
                setType(e.target.value);
                setSelected([]);
              }}
            >
              <option>WHOLESALE</option>
              <option>RETAIL</option>
            </select>
          </label>
        </div>
        {forecasts.data && (
          <>
            <h3>Forecast evidence · choose up to three</h3>
            <div className="forecast-options">
              {forecasts.data.map((f) => (
                <label className="checkbox" key={String(f.id)}>
                  <input
                    type="checkbox"
                    checked={selected.includes(String(f.id))}
                    disabled={
                      !selected.includes(String(f.id)) && selected.length >= 3
                    }
                    onChange={(e) =>
                      setSelected(
                        e.target.checked
                          ? [...selected, String(f.id)]
                          : selected.filter((id) => id !== f.id),
                      )
                    }
                  />
                  <span>
                    {String(f.algorithm)} · {String(f.target_on)}
                    <small>
                      {String(f.predictedPriceBdtPerKg)} BDT/kg · cutoff{" "}
                      {String(f.cutoff_on)} · {String(f.evaluation_status)}
                    </small>
                  </span>
                </label>
              ))}
            </div>
            <p className="muted">
              {demo.data?.enabled
                ? "Demo scenarios use explicitly simulated prices and current synthetic quality evidence."
                : "Only eligible 7/14/30-day targets and fresh actual inputs are accepted."}
              No eligible forecasts can result in insufficient-data advice.
            </p>
          </>
        )}
        <ErrorPanel error={forecasts.error} />
        {batch && (
          <ActionForm
            key={`${batch}:${selected.join(",")}:${language}`}
            title="Generate recommendation"
            path={`/batches/${batch}/recommendations`}
            fixed={{ forecastIds: selected }}
            fields={[
              decimal("transportBdt", {
                required: false,
                hint: "Leave blank if unknown; never assume zero.",
              }),
              decimal("handlingBdt", { required: false }),
              decimal("otherCostBdt", { required: false }),
              decimal("partialSaleKg", { required: false }),
              decimal("partialAdditionalExpenseBdt", { required: false }),
              field("maxQualityAgeHours", {
                type: "integer",
                initial: 24,
                min: 1,
                max: 24,
              }),
              field("maxMarketAgeDays", {
                type: "integer",
                initial: 1,
                min: 0,
                max: 7,
              }),
              select("language", ["en", "bn"], { initial: language }),
            ]}
            onDone={(r) => {
              if (r?.id) setFocused(String(r.id));
            }}
            confirmation="Generate advisory output only. If enabled and configured, the backend may send minimized stock, market and cost facts to Gemini. No customer names, contacts or credentials are included. No business operation is executed."
          />
        )}
      </Card>
      {(detail.data || latest.data) && (
        <AdviceCard data={(detail.data || latest.data)!} />
      )}{" "}
      {batch && !latest.data && (
        <Empty
          text="No recommendation available"
          description="Generate advice explicitly; opening this page never calls Gemini."
        />
      )}
      <ErrorPanel error={detail.error} />
      {context.data && (
        <Card title="Supporting market, inventory and profit context">
          <Details data={context.data} />
        </Card>
      )}
      {batch && (
        <Card title="Recommendation history">
          <ErrorPanel error={history.error} />
          <DataTable
            data={history.data || []}
            columns={[
              "generated_at",
              "action",
              "origin",
              "provider_status",
              "isCurrent",
            ].map((key) => ({ key }))}
            onSelect={(r) => setFocused(String(r.id))}
          />
          <div className="pager">
            <button disabled={!page} onClick={() => setPage(page - 1)}>
              Previous
            </button>
            <span>Page {page + 1}</span>
            <button
              disabled={(history.data?.length || 0) < 20}
              onClick={() => setPage(page + 1)}
            >
              Next
            </button>
          </div>
        </Card>
      )}
    </>
  );
}
