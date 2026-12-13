import { useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { SlidersHorizontal } from "lucide-react";
import { Button } from "@/components/ui/button";
import { PageHeading } from "@/components/common";
import { ActionForm, field, select } from "@/components/forms";
import { FriendlyReference } from "@/components/lookup";
import { useSession, customer } from "@/features/auth/session";
import { GuideView } from "@/features/owned/shared";
import {
  OwnedProductPage,
  RegisteredCarePage,
} from "@/features/owned/products";
import { ProductImage } from "@/features/v7/ProductImage";
import {
  useCatalog,
  useMarketChoice,
  useStocks,
  stockPlace,
  type Stock,
} from "@/features/v4/shared";
import { Advanced } from "@/features/workspace/shared";
import {
  EmptyWarehouse,
  includes,
  LoadState,
  Metrics,
  Status,
  text,
  useProductNames,
} from "@/features/v9/shared";
import { Applications, asEntity, bookingPath } from "./booking";
import { useApi } from "@/hooks/data";
import { params } from "@/api/client";
import { useLocale } from "@/i18n/provider";
import { amount, date } from "@/utils/format";
import type { Entity } from "@/types/api";

const blocked = ["SPOILAGE", "UNUSUAL_SMELL", "PESTS", "SPOILED"];
const summaryPath = "/v10/product-overview/summary";
const overviewPath = (context: string, id: string, market: string) =>
  "/v10/product-overview/" + context + "/" + id + params({ marketId: market });
function useStockDetail(stock: Stock) {
  return useApi<Entity>(
    stock.context === "OWNED"
      ? "/v3/stocks/" + stock.id
      : "/batches/" + stock.id,
  );
}
function useCondition(stock: Stock, detail?: Entity) {
  const quality = useApi<Entity[]>(
    "/batches/" + stock.id + "/quality-inspections",
    stock.context === "BATCH",
  );
  const history =
    stock.context === "OWNED"
      ? (detail?.conditions as Entity[] | undefined)
      : quality.data;
  return {
    condition: text(
      history?.[0]?.condition ?? detail?.conditionAtReceipt ?? "UNKNOWN",
    ),
    history,
  };
}
function StockRow({
  stock,
  warehouseList,
  market,
}: {
  stock: Stock;
  warehouseList: Entity[];
  market: string;
}) {
  const { t } = useLocale(),
    products = useProductNames(),
    detail = useStockDetail(stock);
  const { condition } = useCondition(stock, detail.data);
  const value = useApi<Entity>(
    overviewPath(stock.context, stock.id, market),
    !!market,
  );
  const link = "/product/" + stock.context + "/" + stock.id;
  const place = stockPlace(stock, warehouseList);
  const sell =
    Number(detail.data?.availableQuantityKg ?? stock.quantity) > 0 &&
    !blocked.includes(condition);
  return (
    <article className="wh-row v10-stock">
      <Link className="v10-stock-main" to={link}>
        <ProductImage
          product={products.find(stock.product)}
          productId={stock.product}
        />
        <span>
          <strong>{products.name(stock.product) || stock.name}</strong>
          <small>{place || t("Unavailable")}</small>
          <Status value={condition} />
        </span>
        <span>
          <strong>{amount(stock.quantity, "kg")}</strong>
          <small>
            {value.data?.priceBdtPerKg == null
              ? t("Price unavailable")
              : amount(value.data.priceBdtPerKg) + "/" + t("kg")}
          </small>
          {!!value.data?.priceSource && (
            <small>
              {t(
                value.data.priceSource === "SIMULATED"
                  ? "Simulated price"
                  : "Observed price",
              )}{" "}
              · {date(value.data.priceObservedOn)}
            </small>
          )}
        </span>
      </Link>
      <div className="v10-stock-actions">
        <Link to={link}>{t("View Details")}</Link>
        {sell && (
          <Button asChild>
            <Link to={"/sell?context=" + stock.context + "&stock=" + stock.id}>
              {t("Sell Product")}
            </Link>
          </Button>
        )}
      </div>
    </article>
  );
}
export function MyProductsV10() {
  const { t } = useLocale(),
    { user } = useSession(),
    stocks = useStocks(),
    catalog = useCatalog(),
    products = useProductNames(),
    { market } = useMarketChoice();
  const totals = useApi<Entity>(summaryPath);
  const [search, setSearch] = useState(""),
    [filter, setFilter] = useState("all"),
    [query] = useSearchParams();
  const stored = (stocks.data || []).filter(
    (stock) => Number(stock.quantity) > 0,
  );
  const list = stored.filter(
    (stock) =>
      (!query.get("product") || stock.product === query.get("product")) &&
      (filter === "all" ||
        (filter === "own" && stock.context === "OWNED") ||
        (filter === "third" && stock.context === "BATCH")) &&
      (products.search(search, stock.product) || includes(search, stock.name)),
  );
  const shopper = customer(user?.role || "");
  return (
    <section className="wh-page v10-page">
      <PageHeading
        title="My Products"
        description=""
        action={
          <Button asChild>
            <Link to="/add-products">{t("Add Product")}</Link>
          </Button>
        }
      />
      <section className="wh-summary">
        <Metrics
          values={[
            ["Total stored stock", totals.data?.quantityKg, "kg"],
            [
              "Products",
              stocks.data
                ? new Set(stored.map((stock) => stock.product)).size
                : undefined,
              "count",
            ],
          ]}
        />
      </section>
      <div className="v10-filter">
        <input
          type="search"
          className="wh-search"
          placeholder={t("Search products")}
          aria-label={t("Search products")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <details>
          <summary>
            <SlidersHorizontal size={16} />
            {t("Filters")}
          </summary>
          <div className="v7-chips" role="group" aria-label={t("Filters")}>
            {[
              ["all", "All Products"],
              ["own", "Own Storage"],
              ["third", "Third-party Warehouses"],
              ...(shopper ? [["pending", "Pending Storage Applications"]] : []),
            ].map(([value, label]) => (
              <button
                aria-pressed={filter === value}
                onClick={() => setFilter(value)}
                key={value}
              >
                {t(label)}
              </button>
            ))}
          </div>
        </details>
      </div>
      {filter === "pending" && shopper ? (
        <Applications compact />
      ) : (
        <>
          <LoadState
            loading={stocks.isLoading}
            error={stocks.error || totals.error}
          />
          <div className="wh-list">
            {list.map((stock) => (
              <StockRow
                key={stock.id}
                stock={stock}
                market={market}
                warehouseList={catalog.warehouses}
              />
            ))}
          </div>
          {!stocks.isLoading && !list.length && (
            <EmptyWarehouse
              message={
                search ? "No matching records" : "No products in this view"
              }
              action="Add Product"
              to="/add-products"
            />
          )}
        </>
      )}
      {shopper && (
        <Link className="wh-back" to="/my-requests">
          {t("My Storage Applications")}
        </Link>
      )}
    </section>
  );
}
export function ProductOverview() {
  const { context = "OWNED", id = "" } = useParams(),
    { t } = useLocale(),
    { user } = useSession(),
    stocks = useStocks(),
    catalog = useCatalog(),
    products = useProductNames(),
    { market } = useMarketChoice();
  const found = stocks.data?.find(
    (stock) => stock.id === id && stock.context === context,
  );
  const detail = useApi<Entity>(
    context === "OWNED" ? "/v3/stocks/" + id : "/batches/" + id,
    !!id,
  );
  const stock: Stock = found || {
    id,
    context: context === "OWNED" ? "OWNED" : "BATCH",
    product: text(detail.data?.productId ?? detail.data?.product_id),
    name: text(detail.data?.product_name),
    place: text(detail.data?.storage_name),
    quantity: text(detail.data?.remainingQuantityKg ?? detail.data?.quantityKg),
    stored: text(detail.data?.stored_on ?? detail.data?.depositedAt),
    row: detail.data || {},
  };
  const { condition, history } = useCondition(stock, detail.data);
  const value = useApi<Entity>(
    overviewPath(stock.context, id, market),
    !!detail.data,
  );
  const guidance = useApi<Entity[]>(
    "/v3/guidance/" +
      (context === "OWNED" ? "OWNED" : "WAREHOUSE_BATCH") +
      "/" +
      id,
    !!detail.data,
  );
  const booking = useApi<Entity>(
    bookingPath(detail.data?.requestId ?? detail.data?.request_id),
    context === "BATCH" &&
      !!(detail.data?.requestId ?? detail.data?.request_id),
  );
  const sale =
    Number(detail.data?.availableQuantityKg ?? stock.quantity) > 0 &&
    !blocked.includes(condition);
  const name = products.name(stock.product) || stock.name || t("Product");
  const place = stockPlace(stock, catalog.warehouses);
  return (
    <section className="wh-page v10-page">
      <PageHeading title="Product Overview" description="" />
      <LoadState loading={detail.isLoading} error={detail.error} />
      {detail.data && (
        <>
          <section className="card v10-hero">
            <ProductImage
              product={products.find(stock.product)}
              productId={stock.product}
            />
            <div>
              <h2>{name}</h2>
              <strong>{amount(stock.quantity, "kg")}</strong>
              <p>
                {place || (
                  <FriendlyReference
                    kind="warehouse"
                    value={detail.data.warehouseId}
                  />
                )}
              </p>
              <Status value={condition} />
            </div>
          </section>
          <div className="actions">
            {sale && (
              <Button asChild>
                <Link to={"/sell?context=" + context + "&stock=" + id}>
                  {t("Sell Product")}
                </Link>
              </Button>
            )}
            <Button variant="secondary" asChild>
              <Link to={"/advice?context=" + context + "&stock=" + id}>
                {t("AI Advice")}
              </Link>
            </Button>
          </div>
          <section className="card v10-stack">
            <h2>{t("Financial overview")}</h2>
            <LoadState loading={value.isLoading} error={value.error} />
            <Metrics
              values={[
                [
                  "Recorded acquisition cost",
                  value.data?.acquisitionBdt,
                  "money",
                ],
                [
                  "Estimated market value",
                  value.data?.estimatedValueBdt,
                  "money",
                ],
                [
                  "Estimated unrealized profit",
                  value.data?.estimatedProfitBdt,
                  "money",
                ],
                ...((context === "OWNED"
                  ? [
                      [
                        "Realized sales revenue",
                        value.data?.realizedSalesBdt,
                        "money",
                      ],
                      [
                        "Realized Profit",
                        value.data?.realizedProfitBdt,
                        "money",
                      ],
                      [
                        "Recorded operating costs",
                        value.data?.recordedOperatingCostBdt,
                        "money",
                      ],
                    ]
                  : [
                      [
                        "Accumulated storage cost",
                        value.data?.storageCostBdt,
                        "money",
                      ],
                    ]) as [string, unknown, "money"][]),
              ]}
            />
            {!!value.data?.priceSource && (
              <small>
                {t(
                  value.data.priceSource === "SIMULATED"
                    ? "Simulated price"
                    : "Observed price",
                )}{" "}
                · {date(value.data.priceObservedOn)}
              </small>
            )}
            <Link to={"/prices?product=" + stock.product}>
              {t("Market Prices")}
            </Link>
          </section>
          <div className="actions">
            {context === "OWNED" && (
              <>
                {customer(user?.role || "") &&
                  !stock.row.unit_id &&
                  Number(detail.data.availableQuantityKg ?? stock.quantity) >
                    0 && (
                    <Button asChild variant="secondary">
                      <Link to={"/store?stock=" + id}>
                        {t("Move to Warehouse")}
                      </Link>
                    </Button>
                  )}
                <ActionForm
                  title="Record Product Condition"
                  path={"/v3/stocks/" + id + "/conditions"}
                  fields={[
                    select("condition", [
                      "UNKNOWN",
                      "NORMAL",
                      "COLOR_CHANGED",
                      "UNUSUAL_SMELL",
                      "VISIBLE_DAMAGE",
                      "PESTS",
                      "SPOILAGE",
                      "EXCESS_MOISTURE",
                    ]),
                    field("notes", { required: false }),
                  ]}
                  compactReceipt
                />
              </>
            )}
          </div>
          {!!booking.data?.phase && (
            <Link to={"/my-requests?record=" + booking.data.id}>
              {t("Storage Application")} ·{" "}
              {date(
                booking.data.collectionOn ??
                  asEntity(booking.data.terms).collectionOn,
              )}
            </Link>
          )}
          <Advanced title="Storage and condition history">
            <p>
              {t("Stored on")}: {date(stock.stored)}
            </p>
            {history?.map((entry, index) => (
              <div className="wh-line" key={entry.id ?? index}>
                <Status value={entry.condition} />
                <span>
                  {date(
                    entry.observed_at ??
                      entry.inspectedAt ??
                      entry.inspected_at,
                  )}{" "}
                  {text(entry.notes)}
                </span>
              </div>
            ))}
          </Advanced>
          {!!guidance.data?.[0] ? (
            <Advanced title="Previously saved guidance">
              <GuideView data={guidance.data[0]} />
            </Advanced>
          ) : (
            <small>
              {t("No saved AI guidance")} ·{" "}
              <Link to="/settings/ai">{t("AI Settings")}</Link>
            </small>
          )}
          {context === "OWNED" && Number(detail.data?.costs_complete) !== 1 && <Link to={"/owned/"+id+"#recorded-costs"}>{t("Add missing costs")}</Link>}
      <Advanced title="Transactions and advanced tools">
            {context === "OWNED" ? (
              <OwnedProductPage />
            ) : (
              <RegisteredCarePage />
            )}
            <Link to="/bills?tab=transactions">{t("Transactions")}</Link>
          </Advanced>
        </>
      )}
    </section>
  );
}
