import { ProductImage } from "@/features/v7/ProductImage";
import { params } from "@/api/client";
import { useDemo } from "@/features/demo/demo";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useLocale } from "@/i18n/provider";
import { useApi } from "@/hooks/data";
import { Leaf, ArrowUpRight, ArrowDownRight, Minus } from "lucide-react";
import {
  Card,
  PageHeading,
  ErrorPanel,
  Stat,
  Badge,
  Loading,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { Chart } from "@/components/charts";
import { ForecastingPage } from "@/features/market/pages";
import { Advanced, TextLink, useCommand } from "@/features/workspace/shared";
import { date } from "@/utils/format";
import { useCatalog, useMarketChoice, usePrice, Field } from "./shared";
import type { Entity } from "@/types/api";
// Presentation rounding only: Java and SQLite retain their original monetary precision.
function marketMoney(value: unknown) {
  if (value == null || value === "")
    return document.documentElement.lang === "bn" ? "তথ্য নেই" : "Unavailable";
  return (
    "৳" +
    new Intl.NumberFormat(
      document.documentElement.lang === "bn" ? "bn-BD" : "en-BD",
      { maximumFractionDigits: 2 },
    ).format(Number(value))
  );
}
function Movement({ value }: { value: unknown }) {
  const { t } = useLocale();
  return (
    <span>
      {t(
        (
          {
            INCREASING: "Price increased",
            DECREASING: "Price decreased",
            STABLE: "Price unchanged",
          } as Record<string, string>
        )[String(value)] || "Price change unavailable",
      )}
    </span>
  );
}
function PriceRow({ row, choose }: { row: Entity; choose: () => void }) {
  const { t } = useLocale();
  const Icon =
    row.direction === "INCREASING"
      ? ArrowUpRight
      : row.direction === "DECREASING"
        ? ArrowDownRight
        : Minus;
  return (
    <button className="v6-price-row" onClick={choose}>
      <ProductImage productId={row.productId} />
      <span className="v6-product-name">
        <strong>{String(row.productName)}</strong>
        <small>
          <Icon size={14} aria-hidden="true" />
          <Movement value={row.direction} />
          {row.changeBdt != null && (
            <>
              {" "}
              · {row.direction === "INCREASING" ? "+" : ""}
              {marketMoney(row.changeBdt)}
            </>
          )}
        </small>
      </span>
      <span className="v6-product-price">
        <strong>{marketMoney(row.priceBdtPerKg)}</strong>
        <small>/ {t("kg")}</small>
      </span>
    </button>
  );
}
export function PricesV4() {
  const { t } = useLocale(),
    catalog = useCatalog(),
    choice = useMarketChoice(),
    demo = useDemo();
  const [query, setQuery] = useSearchParams(),
    [search, setSearch] = useState(""),
    [marketSearch, setMarketSearch] = useState(""),
    [type, setType] = useState("WHOLESALE");
  const available = useApi<Entity>(
    "/v4/market-prices" +
      params({ marketId: choice.market, priceType: type, provenance: "AUTO" }),
    !!choice.market,
  );
  const rows = (available.data?.items || []) as Entity[];
  const product = catalog.products.find((p) => p.id === query.get("product"));
  const selected = rows.find((row) => row.productId === product?.id);
  return (
    <section className="v6-market">
      <PageHeading title="Market Prices" description="" />
      <div className="v6-market-controls">
        <label className="field">
          {t("Search markets")}
          <input
            type="search"
            value={marketSearch}
            onChange={(e) => setMarketSearch(e.target.value)}
            placeholder={t("Market name or region")}
          />
          <select
            aria-label={t("Market")}
            value={choice.market}
            onChange={(e) => choice.setMarket(e.target.value)}
          >
            {choice.markets
              .filter(
                (m) =>
                  m.id === choice.market ||
                  [m.name, m.nameEn, m.nameBn, m.regionEn, m.regionBn]
                    .join(" ")
                    .toLowerCase()
                    .includes(marketSearch.toLowerCase()),
              )
              .map((m) => (
                <option key={String(m.id)} value={String(m.id)}>
                  {String(m.name)}
                </option>
              ))}
          </select>
        </label>
        <div className="v6-segmented" role="group" aria-label={t("Price type")}>
          {["WHOLESALE", "RETAIL"].map((value) => (
            <Button
              variant={type === value ? "default" : "secondary"}
              aria-pressed={type === value}
              key={value}
              onClick={() => setType(value)}
            >
              {t(value === "WHOLESALE" ? "Wholesale" : "Retail")}
            </Button>
          ))}
        </div>
      </div>
      {demo.data?.enabled && (
        <small className="muted v6-disclosure">
          {t(
            "University showcase: some prices are illustrative. Check observation details before trading.",
          )}
        </small>
      )}
      {product ? (
        <>
          <Button variant="secondary" onClick={() => setQuery({})}>
            {t("All products")}
          </Button>
          {selected ? (
            <MarketDetail
              key={
                String(product.id) + choice.market + type + selected.provenance
              }
              product={product}
              market={choice.market}
              type={type}
              source={String(selected.provenance)}
            />
          ) : available.isLoading ? (
            <Loading />
          ) : (
            <p>{t("No recorded price")}</p>
          )}
        </>
      ) : (
        <>
          <Field label="Search products" value={search} onChange={setSearch} />
          <small className="muted">
            {t("Last Updated")}: {date(available.data?.latestObservationDate)}
          </small>
          <ErrorPanel error={available.error} />
          {available.isLoading && <Loading />}
          <div className="v6-price-list">
            {rows
              .filter((row) =>
                [
                  row.productName,
                  ...catalog.products
                    .filter((p) => p.id === row.productId)
                    .flatMap((p) => [p.nameEn, p.nameBn]),
                ]
                  .join(" ")
                  .toLowerCase()
                  .includes(search.toLowerCase()),
              )
              .map((row) => (
                <PriceRow
                  key={String(row.productId)}
                  row={{
                    ...row,
                    productName:
                      catalog.products.find((p) => p.id === row.productId)
                        ?.name || row.productName,
                  }}
                  choose={() => setQuery({ product: String(row.productId) })}
                />
              ))}
          </div>
          {!available.isLoading && !rows.length && (
            <p>
              {t("No recorded prices in this market. Choose another market.")}
            </p>
          )}
        </>
      )}
    </section>
  );
}
function MarketDetail({
  product,
  market,
  type,
  source,
}: {
  product: Entity;
  market: string;
  type: string;
  source: string;
}) {
  const { t } = useLocale(),
    data = usePrice(String(product.id), market, type, source),
    command = useCommand();
  const comparisons = useApi<Entity[]>(
    "/v4/market-comparisons" +
      params({ productId: product.id, priceType: type }),
  );
  const choices = useMarketChoice();
  const [forecast, setForecast] = useState<Entity>();
  const price = forecast || data.forecast;
  return (
    <Card translateTitle={false} title={String(product.name)}>
      <ProductImage product={product} className="v7-advice-image" />
      <ErrorPanel error={data.analysis.error || command.error} />
      {data.analysis.isLoading ? (
        <Loading />
      ) : (
        <>
          <div className="stats-grid">
            <Stat
              note=""
              title="Latest available price"
              value={marketMoney(data.latest?.priceBdtPerKg)}
            />
            <Stat
              note=""
              title="Observation date"
              value={date(data.latest?.observed_on)}
            />
            <Stat
              note=""
              title="Future price estimate"
              value={marketMoney(price?.predictedPriceBdtPerKg)}
            />
            <Stat
              note=""
              title="Forecast target date"
              value={date(price?.target_on || price?.targetOn)}
            />
          </div>
          <p>
            <Movement value={(data.analysis.data?.analysis as Entity)?.trend} />{" "}
            · {date(data.latest?.observed_on)}
          </p>
          <Advanced title="Observation details">
            <Badge value={data.provenance} />
            <p>
              {String(data.latest?.source || t("No recorded price"))} ·{" "}
              {t(String(data.latest?.verification || "UNREVIEWED"))}
            </p>
            <p>
              {t("Management responsibility")}:{" "}
              {t("Market Administration team")}
            </p>
            <p>
              {t(
                "Original source and submitting account remain in the historical record.",
              )}
            </p>
          </Advanced>
          <Chart
            title={t("Price history")}
            data={data.series}
            x="observed_on"
            series={["priceBdtPerKg"]}
          />
          <p>
            {t(
              "Future prices are estimates, not promises. Missing information stays unavailable.",
            )}
          </p>
          <details className="v6-comparisons">
            <summary>{t("Available market comparisons")}</summary>
            <ErrorPanel error={comparisons.error} />
            {comparisons.data?.map((row) => (
              <p key={String(row.marketId)}>
                <strong>
                  {String(
                    choices.markets.find((m) => m.id === row.marketId)?.name ||
                      "",
                  )}
                </strong>{" "}
                · {marketMoney(row.priceBdtPerKg)} / {t("kg")} ·{" "}
                {date(row.observedOn)}{" "}
                <small>({t(String(row.provenance))})</small>
              </p>
            ))}
          </details>
          <div className="actions">
            <Button
              variant="secondary"
              disabled={!data.latest || command.pending}
              onClick={async () => {
                const value = await command.run<Entity>("/forecasts", {
                  productId: product.id,
                  marketId: market,
                  priceType: type,
                  provenance: data.provenance,
                  algorithm: "LINEAR_REGRESSION",
                  cutoff: data.latest!.observed_on,
                  windowDays: 30,
                  horizonDays: 7,
                  maximumRatio: "4",
                });
                if (value) setForecast(value);
              }}
            >
              {t("Estimate next week's price")}
            </Button>
            <TextLink to={"/advice?product=" + product.id}>
              {t("Get Selling Advice")}
            </TextLink>
            <TextLink to={"/my-products?product=" + product.id}>
              {t("Find my stored products")}
            </TextLink>
          </div>
          {price?.status === "INSUFFICIENT_DATA" && (
            <p>{t("Not enough information")}</p>
          )}
          <Advanced title="Advanced Analysis">
            <ForecastingPage />
          </Advanced>
        </>
      )}
    </Card>
  );
}
