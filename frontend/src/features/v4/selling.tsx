import { ProductImage } from "@/features/v7/ProductImage";
import { useSession, customer } from "@/features/auth/session";
import { useLocalizedValidation } from "@/hooks/validation";
import { useState, useEffect } from "react";
import { useSearchParams, Link } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import {
  Card,
  ErrorPanel,
  Loading,
  PageHeading,
  Stat,
  Badge,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { useCommand, Advanced, TextLink } from "@/features/workspace/shared";
import { amount, date, today } from "@/utils/format";
import type { Entity } from "@/types/api";
import {
  useStocks,
  useCatalog,
  useMarketChoice,
  stockName,
  stockPlace,
  PriceReference,
  Field,
  type Stock,
} from "./shared";
import { ProductList } from "./products";
const displayed = (row: Entity, key: string, paisa: string) => {
  if (row[key] !== undefined) return row[key];
  if (row[paisa] === undefined || row[paisa] === null) return null;
  const text = String(row[paisa]),
    negative = text.startsWith("-"),
    digits = text.replace("-", "").padStart(3, "0");
  return (negative ? "-" : "") + digits.slice(0, -2) + "." + digits.slice(-2);
};
export function SellV4() {
  const [query, setQuery] = useSearchParams(),
    stocks = useStocks();
  const selected = stocks.data?.find(
    (s) => s.id === (query.get("stock") || query.get("batch")),
  );
  const choose = (stock: Stock) =>
    setQuery({ stock: stock.id, context: stock.context });
  return (
    <>
      <PageHeading
        title="Sell Products"
        description="Choose your product, enter the agreed price, then review."
      />
      {selected ? (
        <SaleForm
          key={selected.id}
          stock={selected}
          clear={() => setQuery({})}
        />
      ) : (
        <>
          <ProductList select={choose} />
          <ReleasedChoices
            choose={(batch, release) =>
              setQuery({ stock: batch, context: "BATCH", release })
            }
          />
        </>
      )}
    </>
  );
}
function ReleasedChoices({
  choose,
}: {
  choose: (batch: string, release: string) => void;
}) {
  const { t } = useLocale(),
    { user } = useSession(),
    stocks = useStocks(),
    catalog = useCatalog();
  const releases = useApi<Entity[]>("/releases?size=100", customer(user!.role));
  if (!customer(user!.role)) return null;
  return (
    <Card title="Released products">
      {(releases.data || [])
        .filter((r) => Number(r.eligibleUnsoldKg ?? r.eligibleQuantityKg) > 0)
        .map((r) => (
          <Button
            key={String(r.id)}
            variant="secondary"
            onClick={() =>
              choose(String(r.batch_id || r.batchId), String(r.id))
            }
          >
            {t(
              stockName(
                stocks.data?.find(
                  (s) => s.id === String(r.batch_id || r.batchId),
                ) || ({ name: "", product: String(r.product_id) } as Stock),
                catalog.products,
              ) || "Product",
            )}{" "}
            · {t("Sell released products")} ·{" "}
            {amount(r.eligibleUnsoldKg ?? r.eligibleQuantityKg, "kg")} ·{" "}
            {date(r.released_at || r.releasedAt)}
          </Button>
        ))}
    </Card>
  );
}
function SaleForm({ stock, clear }: { stock: Stock; clear: () => void }) {
  const validation = useLocalizedValidation();
  const { t } = useLocale(),
    catalog = useCatalog(),
    { market } = useMarketChoice();
  const command = useCommand(),
    previewCommand = useCommand();
  const [query] = useSearchParams();
  const [recordReleased, setRecordReleased] = useState(!!query.get("release"));
  const [quantity, setQuantity] = useState(stock.quantity),
    [price, setPrice] = useState(""),
    [transport, setTransport] = useState(""),
    [handling, setHandling] = useState(""),
    [other, setOther] = useState(""),
    [buyer, setBuyer] = useState(""),
    [sold, setSold] = useState(today()),
    [review, setReview] = useState<Entity>(),
    [result, setResult] = useState<Entity>(),
    [withdrawal, setWithdrawal] = useState<Entity>(),
    [formError, setFormError] = useState(""),
    [chosenRelease, setRelease] = useState(query.get("release") || "");
  const releases = useApi<Entity[]>(
    "/releases?batchId=" + stock.id + "&size=100",
    stock.context === "BATCH",
  );
  const requests = useApi<Entity[]>(
    "/withdrawals?batchId=" + stock.id + "&size=100",
    stock.context === "BATCH",
  );
  const eligible = (releases.data || []).filter(
    (r) => Number(r.eligibleUnsoldKg ?? r.eligibleQuantityKg) > 0,
  );
  const foundRelease =
    eligible.find((r) => r.id === chosenRelease) ||
    (eligible.length === 1 ? eligible[0] : undefined);
  const release = recordReleased ? foundRelease : undefined;
  const collecting = stock.context === "BATCH" && !release;
  useEffect(() => {
    if (release)
      setQuantity(
        String(release.eligibleUnsoldKg ?? release.eligibleQuantityKg),
      );
  }, [release?.id]);
  useEffect(() => {
    const back = (event: Event) => {
      if (!event.defaultPrevented && review) {
        event.preventDefault();
        setReview(undefined);
      }
    };
    window.addEventListener("stockpilot:back", back);
    return () => window.removeEventListener("stockpilot:back", back);
  }, [review]);
  const body = () => ({
    context: release ? "RELEASE" : "OWNED",
    id: release?.id || stock.id,
    quantityKg: quantity,
    priceBdtPerKg: price,
    transportBdt: transport || null,
    handlingBdt: handling || null,
    otherBdt: other || null,
  });
  const name = stockName(stock, catalog.products),
    available = release
      ? String(release.eligibleUnsoldKg ?? release.eligibleQuantityKg)
      : stock.quantity;
  if (result) {
    const sale =
      stock.context === "OWNED"
        ? (result.sales as Entity[] | undefined)?.[0] || {}
        : result;
    return (
      <Card title="Sale completed">
        <div role="status">
          <h2>{name}</h2>
          <div className="stats-grid">
            <Stat
              note=""
              title="Quantity sold"
              value={amount(
                sale.quantityKg ??
                  (sale.quantity_grams
                    ? String(sale.quantity_grams)
                        .padStart(4, "0")
                        .replace(/(.{3})$/, ".$1")
                    : quantity),
                "kg",
              )}
            />
            <Stat
              note=""
              title="Sales revenue"
              value={amount(displayed(sale, "revenueBdt", "revenue_paisa"))}
            />
            <Stat
              note=""
              title="Realized Profit"
              value={amount(
                sale.realizedProfitBdt ??
                  displayed(sale, "profitBdt", "profit_paisa"),
              )}
            />
            <Stat
              note=""
              title="Remaining stock"
              value={
                stock.context === "OWNED"
                  ? amount(result.quantityKg, "kg")
                  : amount(stock.quantity, "kg")
              }
            />
          </div>
          <p>{date(sale.sold_on || sale.sold_at || sale.soldAt || sold)}</p>
          {stock.context === "BATCH" && (
            <p>
              {t(
                "Stock was deducted at release. This sale did not deduct it again.",
              )}
            </p>
          )}
        </div>
        <div className="actions">
          <TextLink to={"/bills?tab=transactions&transaction=" + sale.id}>
            {t("View Transaction")}
          </TextLink>
          <Button onClick={clear}>{t("Sell Another Product")}</Button>
          <TextLink to="/">{t("Return Home")}</TextLink>
        </div>
      </Card>
    );
  }
  return (
    <>
      <Card translateTitle={false} title={name}>
        <ProductImage productId={stock.product} className="v7-advice-image" />
        <p>
          {stockPlace(stock, catalog.warehouses)} · {t("Available Quantity")}:{" "}
          {amount(available, "kg")}
        </p>
        <PriceReference product={stock.product} market={market} />
        <Button variant="secondary" onClick={clear}>
          {t("Choose another product")}
        </Button>
      </Card>
      {stock.context === "BATCH" && (
        <Card title="Collection and sale">
          <div className="actions">
            <Button
              variant={!recordReleased ? "default" : "secondary"}
              disabled={Number(stock.quantity) <= 0}
              onClick={() => {
                setRecordReleased(false);
                setQuantity(stock.quantity);
                setReview(undefined);
              }}
            >
              {t("Request collection")}
            </Button>
            {eligible.length > 0 && (
              <Button
                variant={recordReleased ? "default" : "secondary"}
                onClick={() => {
                  setRecordReleased(true);
                  setReview(undefined);
                }}
              >
                {t("Sell released products")}
              </Button>
            )}
          </div>
          <ol className="v4-timeline">
            {[
              "Request collection",
              "Wait for warehouse approval",
              "Warehouse confirms physical release",
              "Record the eligible sale",
            ].map((text, i) => (
              <li
                key={text}
                className={
                  (i === 0 && requests.data?.length) ||
                  (i === 1 &&
                    requests.data?.some((r) =>
                      ["APPROVED", "RELEASED", "EXECUTED"].includes(
                        String(r.status),
                      ),
                    )) ||
                  (i === 2 && eligible.length)
                    ? "done"
                    : ""
                }
              >
                {t(text)}
              </li>
            ))}
          </ol>
          <p>{t("Only the warehouse team can confirm physical release.")}</p>
          {eligible.length > 1 && (
            <div className="choice-grid">
              {eligible.map((r) => (
                <Button
                  variant={chosenRelease === r.id ? "default" : "secondary"}
                  key={String(r.id)}
                  onClick={() => {
                    setRelease(String(r.id));
                    setReview(undefined);
                  }}
                >
                  {t("Released products")} ·{" "}
                  {amount(r.eligibleUnsoldKg ?? r.eligibleQuantityKg, "kg")} ·{" "}
                  {date(r.released_at || r.releasedAt)}
                </Button>
              ))}
            </div>
          )}
          {requests.data?.map((r) => (
            <p key={String(r.id)}>
              <Badge value={r.status} /> · {amount(r.quantityKg, "kg")}
            </p>
          ))}
        </Card>
      )}
      {withdrawal ? (
        <Card title="Collection requested">
          <p role="status">
            {t(
              "Your request is waiting for warehouse processing. No sale has been recorded.",
            )}
          </p>
          <TextLink to={"/withdrawals?record=" + withdrawal.id}>
            {t("Track collection request")}
          </TextLink>
        </Card>
      ) : review ? (
        <Card title="Review and confirm">
          <h2>{name}</h2>
          <div className="stats-grid">
            {[
              ["Quantity to sell", amount(review.quantityKg, "kg")],
              ["Sales revenue", amount(review.revenueBdt)],
              [
                release ? "Product cost" : "Recorded product and storage costs",
                amount(review.allocatedCostBdt),
              ],
              [
                "Allocated storage cost",
                release
                  ? amount(review.storageCostBdt)
                  : t("Included in recorded costs"),
              ],
              [
                "Additional selling expenses",
                amount(review.sellingExpensesBdt),
              ],
              ["Estimated Profit", amount(review.profitBdt)],
              ["Remaining stock", amount(review.remainingKg, "kg")],
            ].map(([label, value]) => (
              <Stat note="" key={label} title={label} value={value} />
            ))}
          </div>
          {!review.costsComplete && (
            <p className="notice">
              {t("Some costs are unknown. Complete profit cannot be shown.")}
            </p>
          )}
          <p>
            {t(
              "Confirm the actual agreed price and physical handover before recording this sale.",
            )}
          </p>
          <ErrorPanel error={command.error} />
          <div className="actions">
            <Button
              disabled={command.pending}
              onClick={async () => {
                const saved = await command.run<Entity>(
                  release ? "/sales" : "/v3/stocks/" + stock.id + "/sales",
                  release
                    ? {
                        releaseId: release.id,
                        quantityKg: quantity,
                        revenueBdt: review.revenueBdt,
                        transportBdt: transport || null,
                        otherCostBdt: review.otherWithHandlingBdt,
                        soldAt: new Date()
                          .toISOString()
                          .replace(/\.\d{3}Z$/, "Z"),
                        buyerReference: buyer || null,
                      }
                    : {
                        quantityKg: quantity,
                        priceBdtPerKg: price,
                        transportBdt: transport || null,
                        handlingBdt: handling || null,
                        otherBdt: other || null,
                        soldOn: sold,
                        buyer: buyer || null,
                      },
                );
                if (saved) setResult(saved);
              }}
            >
              {t(command.pending ? "Recording sale…" : "Confirm Sale")}
            </Button>
            <Button
              variant="secondary"
              disabled={command.pending}
              onClick={() => setReview(undefined)}
            >
              {t("Edit selling information")}
            </Button>
          </div>
        </Card>
      ) : (
        <Card
          title={
            collecting ? "Request collection" : "Enter selling information"
          }
        >
          <form
            {...validation}
            onSubmit={async (e) => {
              e.preventDefault();
              setFormError("");
              if (release && (!transport || !handling || !other)) {
                setFormError(
                  t(
                    "Confirm or enter all additional selling expenses before continuing.",
                  ),
                );
                return;
              }
              if (collecting) {
                const saved = await command.run<Entity>("/withdrawals", {
                  batchId: stock.id,
                  quantityKg: quantity,
                });
                if (saved) setWithdrawal(saved);
              } else {
                const data = await previewCommand.run<Entity>(
                  "/v4/sale-review",
                  body(),
                );
                if (data) setReview(data);
              }
            }}
          >
            <Field
              label="Quantity to sell (kg)"
              type="number"
              required
              value={quantity}
              onChange={setQuantity}
            />
            <div className="actions">
              <Button
                type="button"
                variant="secondary"
                disabled={Number(available) < 0.002 || previewCommand.pending}
                onClick={async () => {
                  const data = await previewCommand.run<Entity>(
                    "/v4/cost-preview",
                    { quantityKg: available, priceBdtPerKg: "0" },
                  );
                  if (data) setQuantity(String(data.halfKg));
                }}
              >
                {t("Half")}
              </Button>
              <Button
                type="button"
                variant="secondary"
                onClick={() => setQuantity(available)}
              >
                {t("Full quantity")}
              </Button>
            </div>
            {!collecting && (
              <>
                <Field
                  label="Actual agreed price per kg (BDT)"
                  type="number"
                  step="0.000001"
                  required
                  value={price}
                  onChange={setPrice}
                />
                {release && (
                  <Field
                    label="Buyer name or reference"
                    required
                    value={buyer}
                    onChange={setBuyer}
                  />
                )}
                <p className="muted">
                  {t(
                    "Market prices are a reference. Enter the price agreed with your buyer.",
                  )}
                </p>
                <label className="v4-check">
                  <input
                    type="checkbox"
                    checked={
                      transport === "0" && handling === "0" && other === "0"
                    }
                    onChange={(e) => {
                      const value = e.target.checked ? "0" : "";
                      setTransport(value);
                      setHandling(value);
                      setOther(value);
                    }}
                  />
                  {t("I confirm there are no additional selling expenses")}
                </label>
                <Advanced title="Additional information">
                  <Field
                    label="Transport cost (BDT)"
                    type="number"
                    step="0.01"
                    value={transport}
                    onChange={setTransport}
                  />
                  <Field
                    label="Handling cost (BDT)"
                    type="number"
                    step="0.01"
                    value={handling}
                    onChange={setHandling}
                  />
                  <Field
                    label="Other selling expenses (BDT)"
                    type="number"
                    step="0.01"
                    value={other}
                    onChange={setOther}
                  />
                  {!release && (
                    <Field
                      label="Buyer, if known"
                      value={buyer}
                      onChange={setBuyer}
                    />
                  )}
                  {!release && (
                    <Field
                      label="Sale date"
                      type="date"
                      value={sold}
                      onChange={setSold}
                    />
                  )}
                </Advanced>
              </>
            )}
            {formError && <p role="alert">{formError}</p>}
            <ErrorPanel error={previewCommand.error || command.error} />
            <Button
              disabled={
                previewCommand.pending ||
                command.pending ||
                Number(available) <= 0
              }
              type="submit"
            >
              {t(collecting ? "Request collection" : "Review Sale")}
            </Button>
          </form>
        </Card>
      )}
    </>
  );
}
