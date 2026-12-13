import { useEffect } from "react";
import { focusField } from "@/hooks/validation";
import { useState } from "react";
import { useParams, Link, useLocation } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { useLocalizedValidation } from "@/hooks/validation";
import {
  ActionForm,
  Fields,
  field,
  decimal,
  select,
  payload,
  reference,
} from "@/components/forms";
import {
  Card,
  PageHeading,
  ErrorPanel,
  Details,
  Stat,
  Badge,
  DataTable,
  Loading,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { Choice } from "@/features/workspace/customer";
import { useCommand, Advanced, TextLink } from "@/features/workspace/shared";
import { amount, today, date } from "@/utils/format";
import type { Entity } from "@/types/api";
import {
  CarePanel,
  GuideView,
  OwnedStockCards,
  OwnedProductSummary,
} from "./shared";
const costFields = [
  decimal("transportBdt", {
    label: "Transport expense (BDT)",
    required: false,
  }),
  decimal("handlingBdt", { label: "Handling expense (BDT)", required: false }),
  decimal("otherBdt", { label: "Other expense (BDT)", required: false }),
];
export function OwnedProductsPage() {
  return (
    <>
      <PageHeading
        title="My Product Business"
        description="Owned inventory, care, markets and direct sales. Warehouse business receipts are accounted for separately."
      />
      <OwnedProductSummary />
      <OwnedStockCards />
    </>
  );
}
function Projection({
  stock,
  onProjection,
}: {
  stock: Entity;
  onProjection: (id: string) => void;
}) {
  const { t } = useLocale();
  const validation = useLocalizedValidation();
  const [input, setInput] = useState<Entity>({
    quantityKg: stock.quantityKg,
    horizonDays: "7",
  });
  const [result, setResult] = useState<Entity>();
  const command = useCommand();
  return (
    <Card title="When should I sell this product?">
      <div id="sell-comparison" />
      <form
        {...validation}
        onSubmit={async (e) => {
          e.preventDefault();
          const result = await command.run<Entity>(
            "/v3/stocks/" + stock.id + "/projection",
            payload(
              [
                reference("marketId", "/markets"),
                decimal("quantityKg"),
                select("horizonDays", ["7", "14", "30"]),
                ...costFields,
                decimal("additionalStorageBdt", { required: false }),
              ],
              input,
            ),
          );
          if (result) {
            setResult(result);
            onProjection(String(result.projectionId));
          }
        }}
      >
        <Choice
          required
          label="Market"
          path="/markets"
          value={String(input.marketId || "")}
          onChange={(id) => setInput({ ...input, marketId: id })}
        />
        <Fields
          fields={[
            decimal("quantityKg", { label: "Quantity to compare (kg)" }),
            select("horizonDays", ["7", "14", "30"], {
              label: "Compare after how many days?",
            }),
            ...costFields,
            decimal("additionalStorageBdt", {
              label: "Additional future storage expense (BDT), if known",
              required: false,
            }),
          ]}
          value={input}
          setValue={setInput}
        />
        <label className="checkbox-line">
          <input
            type="checkbox"
            onChange={(e) => {
              setInput({
                ...input,
                transportBdt: e.target.checked ? "0" : "",
                handlingBdt: e.target.checked ? "0" : "",
                otherBdt: e.target.checked ? "0" : "",
              });
            }}
          />
          {t("No additional selling expenses")}
        </label>
        <p className="notice">
          {t(
            "Unknown expenses are not zero. A missing net profit means the comparison is incomplete.",
          )}
        </p>
        <ErrorPanel error={command.error} />
        <Button disabled={command.pending}>
          {t(
            command.pending ? "Calculating…" : "Compare selling now and later",
          )}
        </Button>
      </form>
      {result && (
        <section className="projection-result" aria-live="polite">
          <h3>{t(String(result.action))}</h3>
          <div className="two-col">
            <Card title="Sell today">
              <Details
                data={{
                  currentPriceBdtPerKg: result.currentPriceBdtPerKg,
                  observationDate: result.observationDate,
                  quantityKg: result.quantityKg,
                  revenueBdt: result.sellNowRevenueBdt,
                  netProfitBdt: result.sellNowProfitBdt,
                }}
              />
            </Card>
            <Card title="Sell later">
              <Details
                data={{
                  forecastPriceBdtPerKg: result.forecastPriceBdtPerKg,
                  targetOn: result.targetOn,
                  additionalStorageBdt: result.additionalStorageBdt,
                  revenueBdt: result.sellLaterRevenueBdt,
                  netProfitBdt: result.sellLaterProfitBdt,
                }}
              />
            </Card>
          </div>
          <Badge value={result.provenance} />
          <ul>
            {(result.reasons as string[]).map((reason, index) => (
              <li key={index}>{t(reason)}</li>
            ))}
          </ul>
          <Advanced title="Calculation details">
            <Details data={result} />
          </Advanced>
        </section>
      )}
    </Card>
  );
}
export function MarketComparison({ stock }: { stock: Entity }) {
  const { t, language } = useLocale();
  const validation = useLocalizedValidation();
  const [quantity, setQuantity] = useState(String(stock.quantityKg));
  const [choices, setChoices] = useState<Entity[]>([{}, {}]);
  const [result, setResult] = useState<Entity>();
  const [interpretation, setInterpretation] = useState<Entity>();
  const command = useCommand(),
    ai = useCommand();
  return (
    <Card title="Which available market may be better?">
      <div id="market-comparison" />
      <form
        {...validation}
        onSubmit={async (e) => {
          e.preventDefault();
          const response = await command.run<Entity>(
            "/v3/stocks/" + stock.id + "/market-comparison",
            {
              quantityKg: quantity,
              markets: choices.map((row) =>
                payload(
                  [reference("marketId", "/markets"), ...costFields],
                  row,
                ),
              ),
            },
          );
          if (response) setResult(response);
        }}
      >
        <label>
          {t("Quantity (kg)")}
          <input
            type="number"
            required
            min="0.001"
            step="0.001"
            value={quantity}
            onChange={(e) => setQuantity(e.target.value)}
          />
        </label>
        <div className="two-col">
          {choices.map((row, index) => (
            <Card key={index} title={t("Market") + " " + (index + 1)}>
              <Choice
                required
                label={t("Market") + " " + (index + 1)}
                path="/markets"
                value={String(row.marketId || "")}
                onChange={(id) =>
                  setChoices(
                    choices.map((value, i) =>
                      i === index ? { ...value, marketId: id } : value,
                    ),
                  )
                }
              />
              <Fields
                fields={costFields}
                value={row}
                setValue={(value) =>
                  setChoices(
                    choices.map((row, i) => (i === index ? value : row)),
                  )
                }
              />
            </Card>
          ))}
        </div>
        <Button disabled={command.pending}>{t("Compare markets")}</Button>
        <Button
          type="button"
          variant="ghost"
          disabled={choices.length >= 5}
          onClick={() => setChoices([...choices, {}])}
        >
          {t("Add another market")}
        </Button>
        <ErrorPanel error={command.error} />
      </form>
      {result && (
        <>
          <p className="notice">
            {t(
              result.comparable
                ? "Comparable net proceeds use your entered costs."
                : "Missing or stale data: these markets cannot be ranked reliably.",
            )}
          </p>
          <DataTable
            data={result.markets as Entity[]}
            columns={[
              "marketName",
              "priceBdtPerKg",
              "observedOn",
              "netProceedsBdt",
              "profitBdt",
              "provenance",
            ].map((key) => ({ key }))}
          />
          <Button
            disabled={ai.pending}
            onClick={async () => {
              const value = await ai.run<Entity>(
                "/v3/guidance/OWNED/" + stock.id,
                {
                  language,
                  purpose: "MARKET_COMPARISON",
                  projectionId: result.projectionId,
                },
              );
              if (value) setInterpretation(value);
            }}
          >
            {t("Explain the market comparison")}
          </Button>
          <ErrorPanel error={ai.error} />
          {interpretation && <GuideView data={interpretation} />}
        </>
      )}
    </Card>
  );
}
export function OwnedProductPage() {
  const {hash}=useLocation();
  const { id = "" } = useParams();
  const { t } = useLocale();
  const data = useApi<Entity>("/v3/stocks/" + id);
  const [projection, setProjection] = useState<string>();
  const ready=!!data.data;
  useEffect(()=> {
    if(ready && hash==="#recorded-costs") focusField(document.getElementById("recorded-costs"));
  },[hash,ready,id]);
  if (data.error) return <ErrorPanel error={data.error} />;
  if (!data.data) return <Loading />;
  const stock = data.data;
  return (
    <>
      <PageHeading
        title={String(stock.product_name)}
        description="Your product, condition, care, financial results and next action in one place."
      />
      <div className="stats-grid">
        <Stat
          note={t("Recorded values")}
          title="Remaining stock"
          value={amount(stock.quantityKg, "kg")}
        />
        <Stat
          note={t("Recorded values")}
          title="Remaining recorded investment"
          value={amount(stock.remainingInvestmentBdt)}
        />
        <Stat
          note={t("Recorded values")}
          title="Sales revenue"
          value={amount(stock.salesRevenueBdt)}
        />
        <Stat
          note={t("Recorded values")}
          title="Realized profit or loss"
          value={amount(stock.realizedProfitBdt)}
        />
      </div>
      <div className="two-col">
        <Card title="Storage and condition">
          <Badge value={stock.attention} />
          <Details
            data={{
              storageContext: stock.storageContext,
              location: stock.location_name || stock.unit_name,
              daysStored: stock.daysStored,
              storedOn: stock.stored_on,
              origin: stock.origin,
              variety: stock.variety,
              costCompleteness: stock.costCompleteness,
              outstandingExpenseBdt: stock.outstandingExpenseBdt,
            }}
          />
          <p>
            {t(
              "Reported condition and AI suggestions do not certify food safety.",
            )}
          </p>
          <ActionForm
            title="Check Product Condition"
            path={"/v3/stocks/" + id + "/conditions"}
            fields={[
              select("condition", [
                "NORMAL",
                "COLOR_CHANGED",
                "UNUSUAL_SMELL",
                "VISIBLE_DAMAGE",
                "PESTS",
                "SPOILAGE",
                "EXCESS_MOISTURE",
                "UNKNOWN",
              ]),
              field("notes", { required: false }),
              decimal("temperatureCelsius", { required: false }),
              decimal("humidityPercent", { required: false }),
              field("reviewOn", {
                label: "Next inspection date, if known",
                type: "date",
                required: false,
              }),
            ]}
          />
          <Link className="text-link" to="/storage-locations">
            {t("Update storage environment")}
          </Link>
          <Advanced title="Condition history">
            <DataTable
              data={stock.conditions as Entity[]}
              columns={["condition", "notes", "observed_at", "review_on"].map(
                (key) => ({ key }),
              )}
            />
          </Advanced>
        </Card>
        <Card title="Recorded costs">
          <div id="recorded-costs" tabIndex={-1}/>
          <p className="notice">
            {t(
              "New expenses are allocated to remaining stock only. Past sale results are retained.",
            )}
          </p>
          <ActionForm
            title="Record product expense"
            path={"/v3/stocks/" + id + "/expenses"}
            fields={[
              select("category", [
                "ACQUISITION",
                "PRODUCTION",
                "STORAGE",
                "TRANSPORT",
                "HANDLING",
                "MAINTENANCE",
                "OTHER",
              ]),
              decimal("amountBdt"),
              field("paid", { type: "boolean" }),
              field("spentOn", { type: "date", max: today() }),
              field("description", { required: false }),
            ]}
            initial={{ spentOn: today() }}
          />
          <ActionForm
            title="Confirm recorded costs"
            path={"/v3/stocks/" + id + "/cost-attestation"}
            fields={[
              field("allApplicableCostsRecorded", {
                type: "boolean",
                label:
                  "All applicable costs, including zero expenses, are recorded",
              }),
              field("reason"),
            ]}
            confirmation="This confirms completeness for remaining stock only. Earlier incomplete sale profits will remain unknown."
          />
          <Advanced title="Product expense history">
            <DataTable
              data={stock.expenses as Entity[]}
              columns={[
                "category",
                "amountBdt",
                "paid",
                "spent_on",
                "description",
              ].map((key) => ({ key }))}
            />
          </Advanced>
        </Card>
      </div>
      <Projection key={id} stock={stock} onProjection={setProjection} />
      <CarePanel type="OWNED" id={id} projectionId={projection} />
      <MarketComparison stock={stock} />
      <Card title="Record direct sale">
        <div id="record-sale" />
        <p>
          {t(
            "For personally managed stock, this records the sale and deducts quantity exactly once. Registered customer warehouse stock still requires approval and physical release.",
          )}
        </p>
        <ActionForm
          title="Record direct sale"
          path={"/v3/stocks/" + id + "/sales"}
          fields={[
            decimal("quantityKg"),
            decimal("priceBdtPerKg", {
              label: "Actual selling price per kg (BDT)",
            }),
            ...costFields,
            field("soldOn", { type: "date", max: today() }),
            field("buyer", { label: "Buyer, if known", required: false }),
          ]}
          initial={{ soldOn: today() }}
        />
        <DataTable
          data={stock.sales as Entity[]}
          columns={[
            "quantityKg",
            "revenueBdt",
            "allocatedCostBdt",
            "sellingCostBdt",
            "profitBdt",
            "sold_on",
          ].map((key) => ({ key }))}
        />
        <Advanced title="Stock movement history">
          <DataTable
            data={stock.movements as Entity[]}
            columns={["kind", "quantityKg", "created_at"].map((key) => ({
              key,
            }))}
          />
        </Advanced>
      </Card>
    </>
  );
}
export function RegisteredCarePage() {
  const { id = "" } = useParams();
  return (
    <>
      <PageHeading
        title="Product Care Assistant"
        description="Uses authorized recorded warehouse context. Existing inspection, release and sale restrictions remain in force."
      />
      <CarePanel type="WAREHOUSE_BATCH" id={id} />
      <TextLink to={"/inventory?record=" + id}>View warehouse product</TextLink>
    </>
  );
}
