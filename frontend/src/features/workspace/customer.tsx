import { OwnedStockCards } from "@/features/owned/shared";
import { useLocalizedValidation } from "@/hooks/validation";
import { useState, useId, useEffect, lazy, Suspense } from "react";
import { Link } from "react-router-dom";
import {
  Leaf,
  ShoppingBasket,
  Sparkles,
  Truck,
  Plus,
  ArrowUpRight,
} from "lucide-react";
import { useApi } from "@/hooks/data";
import { rows, params } from "@/api/client";
import { useSession } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import { useDemo } from "@/features/demo/demo";
import {
  Card,
  PageHeading,
  Stat,
  Badge,
  Empty,
  Loading,
  ErrorPanel,
  Pager,
  Details,
} from "@/components/common";
import { Reference, ActionForm, decimal, field } from "@/components/forms";
import { FriendlyReference } from "@/components/lookup";
import { Button } from "@/components/ui/button";
import type { Entity, Page } from "@/types/api";
import { amount, date, today } from "@/utils/format";
import { Advanced, Steps, TextLink, useCommand } from "./shared";
const BillingPage = lazy(() =>
  import("@/features/billing/pages").then((m) => ({ default: m.BillingPage })),
);
const WithdrawalsPage = lazy(() =>
  import("@/features/withdrawals/pages").then((m) => ({
    default: m.WithdrawalsPage,
  })),
);
const ReleasesPage = lazy(() =>
  import("@/features/withdrawals/pages").then((m) => ({
    default: m.ReleasesPage,
  })),
);
const SalesPage = lazy(() =>
  import("@/features/withdrawals/pages").then((m) => ({
    default: m.SalesPage,
  })),
);
const MarketPage = lazy(() =>
  import("@/features/market/pages").then((m) => ({ default: m.MarketPage })),
);
const ForecastingPage = lazy(() =>
  import("@/features/market/pages").then((m) => ({
    default: m.ForecastingPage,
  })),
);
const AdvisorPage = lazy(() =>
  import("@/features/advisor/page").then((m) => ({ default: m.AdvisorPage })),
);
const AdviceCard = lazy(() =>
  import("@/features/advisor/page").then((m) => ({ default: m.AdviceCard })),
);
import type { Recommendation } from "@/types/api";
export function Choice({
  label,
  path,
  value,
  onChange,
  required = false,
}: {
  label: string;
  path: string;
  value: string;
  onChange: (id: string) => void;
  required?: boolean;
}) {
  const id = useId();
  const { t } = useLocale();
  return (
    <div className="named-choice">
      <label htmlFor={id}>{t(label)}</label>
      <Reference
        required={required}
        id={id}
        label={t(label)}
        path={path}
        value={value}
        onChange={onChange}
      />
    </div>
  );
}
function ProductCard({ batch }: { batch: Entity }) {
  const { t } = useLocale();
  const risk = useApi<Entity>("/batches/" + batch.id + "/risk");
  return (
    <article className="product-card">
      <div className="product-card-head">
        <span className="product-icon">
          <Leaf size={26} />
        </span>
        <div>
          <h2>
            <FriendlyReference kind="product" value={batch.productId} />
          </h2>
          <p>
            <FriendlyReference kind="warehouse" value={batch.warehouseId} />
          </p>
        </div>
        <Badge value={batch.status} />
      </div>
      <div className="product-quantity">
        {amount(batch.remainingQuantityKg, "kg")}
        <small>{t("Remaining in storage")}</small>
      </div>
      <div className="product-meta">
        <span>
          {t("Stored since")}
          <strong>{date(batch.depositedAt)}</strong>
        </span>
        <span>
          {t("Quality information")}
          <Badge value={risk.data?.level || "Unavailable"} />
        </span>
      </div>
      <div className="actions">
        <TextLink to={"/inventory?record=" + batch.id}>
          {t("View Details")}
        </TextLink>
        <TextLink to={"/sell?batch=" + batch.id + "&mode=collect"}>
          {t("Request Collection")}
        </TextLink>
        <TextLink to={"/sell?batch=" + batch.id}>{t("Start Selling")}</TextLink>
      </div>
      <div className="product-links">
        <Link to={"/prices?product=" + batch.productId}>
          {t("Check Market Price")}
        </Link>
        <Link to={"/advice?batch=" + batch.id}>{t("Get Selling Advice")}</Link>
        <TextLink to={"/product-care/" + batch.id}>
          {t("Product Care Assistant")}
        </TextLink>
      </div>
    </article>
  );
}
export function MyProducts() {
  const { t } = useLocale();
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("ACTIVE");
  const stock = useApi<Page<Entity>>(
    "/batches" + params({ status, page, size: 12 }),
  );
  return (
    <>
      <OwnedStockCards />
      <PageHeading
        title="My Products"
        description="Your stored products, their condition and your next steps."
        action={<TextLink to="/store">{t("Store Products")}</TextLink>}
      />
      <div className="page-tabs">
        <button
          className={status === "ACTIVE" ? "selected" : ""}
          onClick={() => {
            setStatus("ACTIVE");
            setPage(0);
          }}
        >
          {t("In storage")}
        </button>
        <button
          className={status === "EMPTY" ? "selected" : ""}
          onClick={() => {
            setStatus("EMPTY");
            setPage(0);
          }}
        >
          {t("Collected products")}
        </button>
        <Link to="/my-requests">{t("My Requests")}</Link>
        <Link to="/movements">{t("Product History")}</Link>
      </div>
      <ErrorPanel error={stock.error} />
      {stock.isLoading ? (
        <Loading />
      ) : rows(stock.data).length ? (
        <div className="product-grid">
          {rows(stock.data).map((batch) => (
            <ProductCard key={String(batch.id)} batch={batch} />
          ))}
        </div>
      ) : (
        <Card>
          <Empty
            text="You have no stored products yet."
            description="Request storage for your first product. The warehouse team completes inspection and receiving."
          />
          <TextLink to="/store">{t("Store your first product")}</TextLink>
        </Card>
      )}
      <Pager page={page} onPage={setPage} data={stock.data} size={12} />
    </>
  );
}
function useMarket(product: string, market: string) {
  const demo = useDemo();
  const provenance = demo.data?.enabled ? "SIMULATED" : "ACTUAL";
  const from = new Date(Date.parse(today() + "T00:00:00Z") - 179 * 86400000)
    .toISOString()
    .slice(0, 10);
  const analysis = useApi<Entity>(
    "/market-analysis" +
      params({
        productId: product,
        marketId: market,
        priceType: "WHOLESALE",
        provenance,
        from,
        to: today(),
      }),
    !!(product && market),
  );
  const forecasts = useApi<Entity[]>(
    "/forecasts" +
      params({
        productId: product,
        marketId: market,
        priceType: "WHOLESALE",
        provenance,
        size: 100,
      }),
    !!(product && market),
  );
  const series = Array.isArray(analysis.data?.series)
    ? (analysis.data.series as Entity[])
    : [];
  const latest = series.at(-1);
  const forecast =
    forecasts.data?.find(
      (f) =>
        f.algorithm === "LINEAR_REGRESSION" && Number(f.horizon_days) === 7,
    ) || forecasts.data?.[0];
  return { analysis, forecasts, series, latest, forecast, provenance };
}
function MarketSummary({
  product,
  market,
}: {
  product: string;
  market: string;
}) {
  const { t } = useLocale();
  const data = useMarket(product, market);
  return (
    <div className="market-summary">
      <div>
        <small>{t("Latest available price")}</small>
        <strong>
          {data.latest ? amount(data.latest.priceBdtPerKg) : t("Unavailable")}{" "}
          {data.latest && t("per kg")}
        </strong>
        <span>
          {data.latest
            ? date(data.latest.observed_on)
            : t("Not enough market data")}
        </span>
      </div>
      <div>
        <small>{t("Future price estimate")}</small>
        <strong>
          {data.forecast
            ? amount(data.forecast.predictedPriceBdtPerKg)
            : t("Unavailable")}
        </strong>
        <span>
          {data.forecast
            ? date(data.forecast.target_on)
            : t("Generate a forecast when sufficient history is available.")}
        </span>
      </div>
      <Badge value={data.provenance} />
    </div>
  );
}
export function MarketPrices() {
  const { t } = useLocale();
  const demo = useDemo();
  const [product, setProduct] = useState(
    new URLSearchParams(location.search).get("product") || "",
  );
  const [market, setMarket] = useState("");
  const snapshot = useMarket(product, market);
  const command = useCommand();
  const [generated, setGenerated] = useState<Entity>();
  useEffect(() => {
    if (demo.data?.enabled) {
      const scenario = demo.data.scenarios?.find(
        (s) => !product || s.productId === product,
      );
      if (scenario) {
        if (!product) setProduct(scenario.productId);
        if (!market) setMarket(scenario.marketId);
      }
    }
  }, [demo.data?.enabled]);
  const directions: Record<string, string> = {
    INCREASING: "Prices are increasing.",
    DECREASING: "Prices are decreasing.",
    STABLE: "Prices are relatively stable.",
  };
  const Chart = MarketChart;
  return (
    <>
      <PageHeading
        title="Market Prices"
        description="Available observations and estimates. Prices shown here are not guaranteed sale prices."
      />
      <Card title="Choose a product and market">
        <div className="form-grid">
          <Choice
            label="Product"
            path="/products"
            value={product || demo.data?.scenarios?.[0]?.productId || ""}
            onChange={setProduct}
          />
          <Choice
            label="Market"
            path="/markets"
            value={market}
            onChange={setMarket}
          />
        </div>
        {product && market ? (
          <>
            <MarketSummary product={product} market={market} />
            <p className="price-direction">
              {t(
                directions[
                  String(
                    (snapshot.analysis.data?.analysis as Entity | undefined)
                      ?.trend,
                  )
                ] || "Not enough market data",
              )}
            </p>
            <Chart series={snapshot.series} />
            <Button
              disabled={command.pending}
              onClick={async () => {
                const result = await command.run<Entity>("/forecasts", {
                  productId: product,
                  marketId: market,
                  priceType: "WHOLESALE",
                  provenance: snapshot.provenance,
                  algorithm: "LINEAR_REGRESSION",
                  cutoff: today(),
                  windowDays: 30,
                  horizonDays: 7,
                  maximumRatio: "4",
                });
                if (result) setGenerated(result);
              }}
            >
              {t("Estimate future prices")}
            </Button>
            <p className="muted">
              {t(
                "Uses Java linear regression with 30 days of history and a 7-day horizon. Open Advanced Analysis for other algorithms.",
              )}
            </p>
            {generated && !generated.id && (
              <p className="notice">{t("Not enough market data")}</p>
            )}
            <ErrorPanel error={command.error || snapshot.analysis.error} />
          </>
        ) : (
          <Empty
            text="Choose a product and market to see available prices."
            description="Actual observations and simulated demo prices stay clearly labeled."
          />
        )}
      </Card>
      <Advanced title="Advanced Analysis">
        <ForecastingPage />
        <MarketPage />
      </Advanced>
    </>
  );
}
const DataChart = lazy(() =>
  import("@/components/charts").then((m) => ({ default: m.Chart })),
);
function MarketChart({ series }: { series: Entity[] }) {
  return (
    <Suspense fallback={<Loading />}>
      <DataChart
        title="Price history"
        x="date"
        series={["price"]}
        data={series.map((row) => ({
          date: row.observed_on,
          price: row.priceBdtPerKg,
        }))}
      />
    </Suspense>
  );
}
export function SmartAdvice() {
  const { t, language } = useLocale();
  const validation = useLocalizedValidation();
  const { user } = useSession();
  const demo = useDemo();
  const [batch, setBatch] = useState(
    new URLSearchParams(location.search).get("batch") || "",
  );
  const [market, setMarket] = useState("");
  const [zero, setZero] = useState(false);
  const [costs, setCosts] = useState({
    transportBdt: "",
    handlingBdt: "",
    otherCostBdt: "",
  });
  const [result, setResult] = useState<Recommendation>();
  const command = useCommand();
  const scenario = demo.data?.scenarios?.find(
    (s) => s.ownerEmail === user?.email && (!batch || s.batchId === batch),
  );
  const selected = batch || scenario?.batchId || "";
  const selectedMarket = market || scenario?.marketId || "";
  const stock = useApi<Entity>(
    selected ? "/batches/" + selected : "",
    !!selected,
  );
  const evidence = useMarket(
    String(stock.data?.productId || ""),
    selectedMarket,
  );
  const [partial, setPartial] = useState("");
  const [additional, setAdditional] = useState("");
  useEffect(() => {
    if (result) document.getElementById("advice-outcome")?.focus();
  }, [result]);
  const outcomes: Record<string, string> = {
    SELL_NOW: "Consider selling now.",
    HOLD: "Consider waiting.",
    PARTIAL_SELL: "Consider selling part of your stock.",
    SELL_URGENTLY: "Consider selling soon.",
    WITHDRAW: "Arrange collection and check product condition.",
    INSUFFICIENT_DATA: "Not enough information to provide advice.",
  };
  return (
    <>
      <PageHeading
        title="When should I sell my products?"
        description="Compare supported choices using your stock, quality information and available market data."
      />
      <Card title="Choose what to review">
        <div className="form-grid">
          <Choice
            label="My stored product"
            path="/batches"
            value={selected}
            onChange={(id) => {
              setBatch(id);
              setResult(undefined);
            }}
          />
          <Choice
            label="Market"
            path="/markets"
            value={selectedMarket}
            onChange={setMarket}
          />
        </div>
        {selected && selectedMarket && (
          <MarketSummary
            product={String(stock.data?.productId || "")}
            market={selectedMarket}
          />
        )}
        <form
          {...validation}
          onSubmit={async (e) => {
            e.preventDefault();
            const ids = [7, 14, 30]
              .map((h) =>
                evidence.forecasts.data?.find(
                  (f) =>
                    Number(f.horizon_days) === h &&
                    f.algorithm === "LINEAR_REGRESSION",
                ),
              )
              .filter(Boolean)
              .map((f) => String(f!.id));
            const response = await command.run<Recommendation>(
              "/batches/" + selected + "/recommendations",
              {
                forecastIds: ids,
                ...costs,
                language,
                maxQualityAgeHours: 24,
                maxMarketAgeDays: 1,
                ...(partial
                  ? {
                      partialSaleKg: partial,
                      partialAdditionalExpenseBdt: additional,
                    }
                  : {}),
              },
            );
            if (response) setResult(response);
          }}
        >
          <p>
            {t(
              "Tell us any additional selling expenses. Enter zero only when no such expense applies.",
            )}
          </p>
          <label className="checkbox-line">
            <input
              type="checkbox"
              checked={zero}
              onChange={(e) => {
                setZero(e.target.checked);
                setCosts(
                  e.target.checked
                    ? { transportBdt: "0", handlingBdt: "0", otherCostBdt: "0" }
                    : { transportBdt: "", handlingBdt: "", otherCostBdt: "" },
                );
              }}
            />
            {t("No additional selling expenses")}
          </label>
          <div className="form-grid">
            {(["transportBdt", "handlingBdt", "otherCostBdt"] as const).map(
              (key, index) => (
                <label key={key}>
                  {t(
                    [
                      "Transport expense (BDT)",
                      "Handling expense (BDT)",
                      "Other expense (BDT)",
                    ][index],
                  )}
                  <input
                    type="number"
                    min="0"
                    step="0.01"
                    required
                    value={costs[key]}
                    onChange={(e) => {
                      setZero(false);
                      setCosts({ ...costs, [key]: e.target.value });
                    }}
                  />
                </label>
              ),
            )}
          </div>
          <Advanced title="Review a partial-sale scenario">
            <div className="form-grid">
              <label>
                {t("Quantity to sell now (kg)")}
                <input
                  type="number"
                  min="0.001"
                  step="0.001"
                  value={partial}
                  onChange={(e) => setPartial(e.target.value)}
                />
              </label>
              <label>
                {t("Additional combined-sale expense (BDT)")}
                <input
                  type="number"
                  min="0"
                  step="0.01"
                  required={!!partial}
                  value={additional}
                  onChange={(e) => setAdditional(e.target.value)}
                />
              </label>
            </div>
          </Advanced>
          <ErrorPanel
            error={
              command.error ||
              evidence.forecasts.error ||
              evidence.analysis.error
            }
          />
          <Button
            disabled={
              command.pending ||
              !selected ||
              !selectedMarket ||
              !stock.data ||
              evidence.forecasts.isFetching ||
              evidence.analysis.isFetching
            }
            type="submit"
          >
            <Sparkles size={18} />
            {t(command.pending ? "Reviewing…" : "Get selling advice")}
          </Button>
        </form>
        <p className="muted">
          {t(
            "Local analysis works without Gemini. Optional AI explanations can be enabled in AI Settings.",
          )}{" "}
          <Link className="text-link" to="/settings/ai">
            {t("AI Settings")}
          </Link>
        </p>
      </Card>
      {result && (
        <>
          <Card className="plain-advice" title="Your selling advice">
            <Badge value={result.origin} />
            <h2 id="advice-outcome" tabIndex={-1}>
              {t(
                outcomes[String(result.action)] ||
                  "Not enough information to provide advice.",
              )}
            </h2>
            <p>{result.explanation}</p>
            <p className="notice">
              {t(
                "Prices and profit estimates are uncertain. Advice never sells or collects your products automatically.",
              )}
            </p>
            <TextLink to={"/sell?batch=" + selected}>
              {t("Review collection or selling options")}
            </TextLink>
          </Card>
          <Advanced title="Why this advice?">
            <AdviceCard data={result} />
          </Advanced>
        </>
      )}
      <Advanced title="Recommendation history and advanced tools">
        <AdvisorPage />
      </Advanced>
    </>
  );
}
export function SellJourney() {
  const { t } = useLocale();
  const validation = useLocalizedValidation();
  const [batch, setBatch] = useState(
    new URLSearchParams(location.search).get("batch") || "",
  );
  const [quantity, setQuantity] = useState("");
  const [market, setMarket] = useState("");
  const [path, setPath] = useState(
    new URLSearchParams(location.search).get("mode") === "collect"
      ? "collect"
      : "sell",
  );
  const [result, setResult] = useState<Entity>();
  const [projection, setProjection] = useState<Entity>();
  const command = useCommand();
  const analysis = useCommand();
  const stock = useApi<Entity>(batch ? "/batches/" + batch : "", !!batch);
  const evidence = useMarket(String(stock.data?.productId || ""), market);
  return (
    <>
      <PageHeading
        title="Sell or Collect Products"
        description="Choose your products, review available information and request the next supported step."
      />
      <Steps
        current={result ? 4 : batch ? 1 : 0}
        labels={[
          "Choose products",
          "Choose quantity",
          "Review information",
          "Request collection",
          "Track progress",
        ]}
      />
      <Card title="Choose your stored products">
        <Choice
          label="My stored product"
          path="/batches"
          value={batch}
          onChange={setBatch}
        />
        {stock.data && (
          <>
            <div className="product-quantity">
              {amount(stock.data.remainingQuantityKg, "kg")}
              <small>{t("Available in storage")}</small>
            </div>
            <form
              {...validation}
              onSubmit={async (e) => {
                e.preventDefault();
                const response = await command.run<Entity>("/withdrawals", {
                  batchId: batch,
                  quantityKg: quantity,
                });
                if (response) setResult(response);
              }}
            >
              <label>
                {t("Quantity to collect (kg)")}
                <input
                  type="number"
                  min="0.001"
                  step="0.001"
                  required
                  value={quantity}
                  onChange={(e) => setQuantity(e.target.value)}
                />
              </label>
              <Choice
                label="Market (optional for collection)"
                path="/markets"
                value={market}
                onChange={setMarket}
              />
              {market && (
                <MarketSummary
                  product={String(stock.data.productId)}
                  market={market}
                />
              )}
              <div className="actions">
                <TextLink to={"/prices?product=" + stock.data.productId}>
                  {t("Check Market Price")}
                </TextLink>
                <TextLink to={"/advice?batch=" + batch}>
                  {t("Get Selling Advice")}
                </TextLink>
              </div>
              <fieldset className="path-options">
                <legend>{t("What would you like to do?")}</legend>
                <label>
                  <input
                    type="radio"
                    name="path"
                    checked={path === "collect"}
                    onChange={() => setPath("collect")}
                  />
                  <span>
                    <strong>{t("Collect my products")}</strong>
                    <small>
                      {t(
                        "Request approval, then arrange physical collection with the warehouse.",
                      )}
                    </small>
                  </span>
                </label>
                <label>
                  <input
                    type="radio"
                    name="path"
                    checked={path === "sell"}
                    onChange={() => setPath("sell")}
                  />
                  <span>
                    <strong>{t("Prepare to sell")}</strong>
                    <small>
                      {t(
                        "Request collection first. After approval, confirm warehouse-assisted sale terms or record a sale after release.",
                      )}
                    </small>
                  </span>
                </label>
              </fieldset>
              <p className="notice">
                {t(
                  "Submitting this request does not sell products or deduct inventory. Warehouse approval and physical release are separate steps.",
                )}
              </p>
              <ErrorPanel error={command.error} />
              <Button disabled={command.pending || !!result}>
                {t("Request collection approval")}
              </Button>
            </form>
            <Advanced title="Review a financial scenario">
              <p>
                {t(
                  "This compares the full remaining batch. It is an estimate, not the price of your requested collection quantity.",
                )}
              </p>
              <Button
                disabled={!evidence.forecast || analysis.pending}
                onClick={async () => {
                  const response = await analysis.run<Entity>(
                    "/batches/" + batch + "/profit-projection",
                    {
                      forecastId: evidence.forecast?.id,
                      transportBdt: "0",
                      handlingBdt: "0",
                      otherCostBdt: "0",
                      maxQualityAgeHours: 24,
                      maxMarketAgeDays: 1,
                    },
                  );
                  if (response) setProjection(response);
                }}
              >
                {t("Estimate with no additional selling expenses")}
              </Button>
              <ErrorPanel error={analysis.error} />
              {projection && <Details data={projection} />}
            </Advanced>
          </>
        )}
        {result && (
          <div className="success-receipt">
            <h2>{t("Your collection request has been submitted")}</h2>
            <Badge value={result.status} />
            <p>
              {t(
                "The warehouse manager reviews the quantity. Your stock changes only when the warehouse records physical release.",
              )}
            </p>
            <TextLink to={"/withdrawals?record=" + result.id}>
              {t("Track collection request")}
            </TextLink>
          </div>
        )}
      </Card>
      <Card title="After approval and physical release">
        <p>
          {t(
            "Confirm any warehouse-assisted sale terms only after approval. For a sale you arrange yourself, choose an eligible released product and record the actual sale.",
          )}
        </p>
        <div className="actions">
          <TextLink to="/withdrawals">{t("View collection requests")}</TextLink>
          <TextLink to="/releases">
            {t("Record a released-product sale")}
          </TextLink>
          <TextLink to="/sales">{t("View recorded sales")}</TextLink>
        </div>
      </Card>
      <Advanced title="Collection requests and release history">
        <WithdrawalsPage />
        <ReleasesPage />
      </Advanced>
    </>
  );
}
export function MoneyHub() {
  const { t } = useLocale();
  const { user } = useSession();
  const [tab, setTab] = useState("bills");
  return (
    <>
      <PageHeading
        title="Bills & Profit"
        description="Storage charges, payments and actual sales results are shown separately."
      />
      <div className="page-tabs">
        <button
          className={tab === "bills" ? "selected" : ""}
          onClick={() => setTab("bills")}
        >
          {t("My Bills")}
        </button>
        <button
          className={tab === "sales" ? "selected" : ""}
          onClick={() => setTab("sales")}
        >
          {t("Income & Profit")}
        </button>
      </div>
      <p className="notice">
        {t(
          "Manual receipts are recorded by authorized warehouse managers. There is no online payment gateway.",
        )}
      </p>
      {tab === "bills" ? <BillingPage /> : <SalesPage />}
    </>
  );
}
