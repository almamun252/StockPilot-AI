import { ActionForm, select, field } from "@/components/forms";
import { GuideView } from "@/features/owned/shared";
import { useState } from "react";
import { Link, useSearchParams, useParams } from "react-router-dom";
import {
  Leaf,
  Plus,
  ShoppingBasket,
  Sparkles,
  ChartNoAxesCombined,
} from "lucide-react";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { useSession } from "@/features/auth/session";
import {
  Card,
  ErrorPanel,
  Loading,
  PageHeading,
  Stat,
  Badge,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { ActionCard, Advanced, TextLink } from "@/features/workspace/shared";
import {
  OwnedProductPage,
  RegisteredCarePage,
} from "@/features/owned/products";
import { OwnerWorkspace } from "@/features/owned/business";
import { useOwnedWorkspace } from "@/features/owned/shared";
import { amount, date } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
import {
  useStocks,
  useCatalog,
  useMarketChoice,
  stockName,
  stockPlace,
  PriceReference,
  ContextBadge,
  type Stock,
} from "./shared";
export function ProductCardV4({
  stock,
  market,
  select,
}: {
  stock: Stock;
  market: string;
  select?: (stock: Stock) => void;
}) {
  const { t } = useLocale(),
    catalog = useCatalog();
  const detail = useApi<Entity>(
    stock.context === "OWNED"
      ? "/v3/stocks/" + stock.id
      : "/batches/" + stock.id + "/risk",
  );
  const condition =
    stock.context === "OWNED"
      ? (detail.data?.conditions as Entity[] | undefined)?.[0]?.condition
      : detail.data?.level || detail.data?.condition;
  const blocked =
    stock.context === "OWNED"
      ? ["SPOILAGE", "UNUSUAL_SMELL", "PESTS"].includes(String(condition))
      : false;
  const name = stockName(stock, catalog.products);
  return (
    <article className="card v4-product">
      <div className="v4-product-title">
        <Leaf aria-hidden size={27} />
        <div>
          <h2>{t(name || "Product")}</h2>
          <ContextBadge stock={stock} />
        </div>
      </div>
      <strong className="product-quantity">
        {amount(stock.quantity, "kg")}
      </strong>
      <p>
        {stockPlace(stock, catalog.warehouses)} · {date(stock.stored)}
      </p>
      <p>
        {t("Product Condition")}: <Badge value={condition || "UNKNOWN"} />
      </p>
      <PriceReference product={stock.product} market={market} />
      {blocked && (
        <p className="notice">
          {t("Update the physical assessment before selling.")}
        </p>
      )}
      {stock.context === "BATCH" && (
        <small>
          {t("Collection and physical release are required before a sale.")}
        </small>
      )}
      <div className="actions">
        {select ? (
          <Button
            disabled={Number(stock.quantity) <= 0 || blocked}
            onClick={() => select(stock)}
          >
            {t("Select product")}
          </Button>
        ) : (
          <>
            <TextLink to={"/product/" + stock.context + "/" + stock.id}>
              {t("View Details")}
            </TextLink>
            {Number(stock.quantity) <= 0 || blocked ? (
              <Button disabled>{t("Sell Product")}</Button>
            ) : (
              <Button asChild>
                <Link
                  to={"/sell?context=" + stock.context + "&stock=" + stock.id}
                >
                  {t("Sell Product")}
                </Link>
              </Button>
            )}
            <TextLink
              to={"/advice?context=" + stock.context + "&stock=" + stock.id}
            >
              {t("Get Advice")}
            </TextLink>
          </>
        )}
      </div>
    </article>
  );
}
export function ProductList({ select }: { select?: (stock: Stock) => void }) {
  const { t } = useLocale(),
    stocks = useStocks(),
    catalog = useCatalog(),
    { market } = useMarketChoice();
  const [query] = useSearchParams();
  const [search, setSearch] = useState(""),
    [filter, setFilter] = useState("ALL"),
    [page, setPage] = useState(0);
  const list = (stocks.data || []).filter(
    (s) =>
      (!query.get("product") || s.product === query.get("product")) &&
      (!select || Number(s.quantity) > 0) &&
      (stockName(s, catalog.products) + " " + t(stockName(s, catalog.products)))
        .toLocaleLowerCase()
        .includes(search.toLocaleLowerCase()) &&
      (filter === "ALL" ||
        (filter === "BATCH" && s.context === "BATCH") ||
        (filter === "PERSONAL" && s.context === "OWNED" && !s.row.unit_id) ||
        (filter === "COMMERCIAL" && s.context === "OWNED" && !!s.row.unit_id)),
  );
  return (
    <>
      <label className="field">
        {t("Search products")}
        <input
          type="search"
          value={search}
          onChange={(e) => {
            setSearch(e.target.value);
            setPage(0);
          }}
        />
      </label>
      <div className="page-tabs">
        {[
          ["ALL", "All products"],
          ["PERSONAL", "Personal storage"],
          ["COMMERCIAL", "Own warehouse"],
          ["BATCH", "Third-party warehouse"],
        ]
          .filter(
            ([key]) =>
              key === "ALL" ||
              (stocks.data || []).some((s) =>
                key === "BATCH"
                  ? s.context === "BATCH"
                  : s.context === "OWNED" &&
                    (key === "COMMERCIAL" ? !!s.row.unit_id : !s.row.unit_id),
              ),
          )
          .map(([key, label]) => (
            <button
              key={key}
              className={filter === key ? "selected" : ""}
              onClick={() => {
                setFilter(key);
                setPage(0);
              }}
            >
              {t(label)}
            </button>
          ))}
      </div>
      <ErrorPanel error={stocks.error} />
      {stocks.isLoading ? (
        <Loading />
      ) : (
        <div className="product-grid">
          {list.slice(page * 12, page * 12 + 12).map((stock) => (
            <ProductCardV4
              key={stock.id}
              stock={stock}
              market={market}
              select={select}
            />
          ))}
        </div>
      )}
      {!stocks.isLoading && !list.length && (
        <Card title="No products found">
          <TextLink to="/add-products">{t("Add your first product")}</TextLink>
        </Card>
      )}
      {list.length > 12 && (
        <div className="actions">
          <Button disabled={!page} onClick={() => setPage(page - 1)}>
            {t("Previous")}
          </Button>
          <Button
            disabled={(page + 1) * 12 >= list.length}
            onClick={() => setPage(page + 1)}
          >
            {t("Next")}
          </Button>
        </div>
      )}
    </>
  );
}
export function ProductsV4() {
  const { t } = useLocale();
  return (
    <>
      <PageHeading
        title="My Products"
        description="Choose a product to sell, check prices or get advice."
        action={<TextLink to="/add-products">{t("Add Products")}</TextLink>}
      />
      <ProductList />
    </>
  );
}
export function HomeV4() {
  const { t } = useLocale(),
    { user } = useSession(),
    workspace = useOwnedWorkspace();
  const accounts = useApi<Entity>("/v4/accounts"),
    stocks = useStocks();
  const notices = useApi<Page<Entity>>("/notifications?size=3");
  return (
    <>
      <PageHeading
        title="What would you like to do today?"
        description={user!.displayName}
      />
      {!!workspace.data?.warehouses.length && <OwnerWorkspace />}
      <div className="goal-grid">
        {[
          ["/add-products", "Add Products", <Plus />],
          ["/sell", "Sell Products", <ShoppingBasket />],
          ["/prices", "Market Prices", <ChartNoAxesCombined />],
          ["/advice", "Smart Advice", <Sparkles />],
        ].map(([to, title, icon]) => (
          <ActionCard
            key={String(to)}
            to={String(to)}
            title={String(title)}
            description=""
            icon={icon}
          />
        ))}
      </div>
      <ErrorPanel error={accounts.error} />
      <div className="stats-grid">
        <Stat
          note=""
          title="Stored quantity"
          value={amount(accounts.data?.storedQuantityKg, "kg")}
        />
        <Stat
          note=""
          title="Realized Profit"
          value={amount(accounts.data?.profitBdt)}
        />
        <Stat
          note=""
          title="Outstanding Bill"
          value={amount(accounts.data?.outstandingBdt)}
        />
      </div>
      {stocks.data?.length === 0 && (
        <TextLink to="/add-products">{t("Add your first product")}</TextLink>
      )}
      {Number(accounts.data?.outstandingBdt) > 0 && (
        <p className="notice">
          <Link to="/bills?tab=bills">
            {t("Review an outstanding warehouse bill")}
          </Link>
        </p>
      )}
      <div className="product-grid">
        {notices.data?.items?.map((n) => (
          <Card
            key={String(n.id)}
            title={String(n.title || t("Product reminder"))}
          >
            <p>{String(n.message || n.body || "")}</p>
            <TextLink to="/notifications">{t("View reminder")}</TextLink>
          </Card>
        ))}
      </div>
      <TextLink to="/my-products">{t("Find my stored products")}</TextLink>
    </>
  );
}
export function ProductDetailV4() {
  const { context = "OWNED", id = "" } = useParams(),
    { t } = useLocale(),
    [query] = useSearchParams();
  const stocks = useStocks(),
    catalog = useCatalog(),
    { market } = useMarketChoice();
  const stock = stocks.data?.find((s) => s.id === id && s.context === context);
  const detail = useApi<Entity>(
    context === "OWNED" ? "/v3/stocks/" + id : "/batches/" + id,
  );
  const condition = useApi<Entity[]>(
    "/batches/" + id + "/quality-inspections",
    context !== "OWNED",
  );
  const history = useApi<Entity[]>(
    "/v3/guidance/" +
      (context === "OWNED" ? "OWNED" : "WAREHOUSE_BATCH") +
      "/" +
      id,
  );
  if (stocks.isLoading || detail.isLoading) return <Loading />;
  const observations = (
    context === "OWNED" ? detail.data?.conditions : condition.data
  ) as Entity[] | undefined;
  return (
    <>
      <PageHeading
        title={stock ? stockName(stock, catalog.products) : "Product"}
        description="Your product, condition and next steps."
      />
      <ErrorPanel error={stocks.error || detail.error} />
      <div className="actions">
        <Button asChild>
          <Link to={"/sell?context=" + context + "&stock=" + id}>
            {t("Sell Product")}
          </Link>
        </Button>
        <TextLink to={"/advice?context=" + context + "&stock=" + id}>
          {t("Get Advice")}
        </TextLink>
        {context === "OWNED" && (
          <ActionForm
            title="Update Condition"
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
          />
        )}
      </div>
      {stock && (
        <Card title={stockName(stock, catalog.products)}>
          <strong className="product-quantity">
            {amount(stock.quantity, "kg")}
          </strong>
          <p>
            {stockPlace(stock, catalog.warehouses)} · {date(stock.stored)}
          </p>
          <p>
            {t("Days stored")}:{" "}
            {String(detail.data?.daysStored ?? t("Unavailable"))}
          </p>
          <p>
            {t("Product Condition")}:{" "}
            <Badge value={observations?.[0]?.condition || "UNKNOWN"} />
          </p>
          <PriceReference product={stock.product} market={market} />
          <TextLink to={"/prices?product=" + stock.product}>
            {t("Market Prices")}
          </TextLink>
        </Card>
      )}
      {context === "OWNED" && detail.data && (
        <div className="stats-grid">
          <Stat
            note=""
            title="Remaining recorded investment"
            value={amount(detail.data.remainingInvestmentBdt)}
          />
          <Stat
            note=""
            title="Sales revenue"
            value={amount(detail.data.salesRevenueBdt)}
          />
          <Stat
            note=""
            title="Realized Profit"
            value={amount(detail.data.realizedProfitBdt)}
          />
        </div>
      )}
      {history.data?.[0] && (
        <Card title="Previously saved guidance">
          <GuideView data={history.data[0]} />
        </Card>
      )}
      <details
        className="advanced-tools"
        open={query.get("section") === "markets" || undefined}
      >
        <summary>{t("More product details and comparisons")}</summary>
        <div className="advanced-body">
          {context === "OWNED" ? <OwnedProductPage /> : <RegisteredCarePage />}
        </div>
      </details>
      <TextLink to="/bills?tab=transactions">{t("Transactions")}</TextLink>
    </>
  );
}
