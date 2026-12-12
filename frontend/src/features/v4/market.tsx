import { params } from "@/api/client";
import { useDemo } from "@/features/demo/demo";
import { useState } from "react";
import { useSearchParams, Link } from "react-router-dom";
import { useLocale } from "@/i18n/provider";
import { useApi } from "@/hooks/data";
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
import { amount, date, today } from "@/utils/format";
import { useCatalog, useMarketChoice, usePrice, Field } from "./shared";
import type { Entity } from "@/types/api";
function Movement({ value }: { value: unknown }) {
  const { t } = useLocale();
  return (
    <span>
      {t(
        (
          {
            INCREASING: "Price increased",
            DECREASING: "Price decreased",
            STABLE: "Relatively stable",
          } as Record<string, string>
        )[String(value)] || "Not enough information",
      )}
    </span>
  );
}
function PriceRow({ row, choose }: { row: Entity; choose: () => void }) {
  const { t } = useLocale();
  return (
    <button className="card v4-market-row" onClick={choose}>
      <span>
        <strong>{t(String(row.productName))}</strong>
        <small>
          <Movement value={row.trend} />
        </small>
      </span>
      <span>
        <strong>
          {amount(row.priceBdtPerKg)} / {t("kg")}
        </strong>
        <small>
          {date(row.observedOn)} · {t(String(row.provenance))}
        </small>
        <small>{String(row.source || "")}</small>
        {String(row.observedOn) !== today() && (
          <small>{t("Older observation")}</small>
        )}
      </span>
    </button>
  );
}
export function PricesV4() {
  const { t } = useLocale(),
    catalog = useCatalog(),
    choice = useMarketChoice();
  const [query, setQuery] = useSearchParams(),
    [search, setSearch] = useState(""),
    [type, setType] = useState("WHOLESALE");
  const demo = useDemo();
  const available = useApi<Entity>(
    "/v4/market-prices" +
      params({
        marketId: choice.market,
        priceType: type,
        provenance: demo.data?.enabled ? "SIMULATED" : "ACTUAL",
      }),
    !!choice.market && !demo.isLoading,
  );
  const product = catalog.products.find((p) => p.id === query.get("product"));
  return (
    <>
      <PageHeading
        title="Market Prices"
        description="Recorded prices to help you plan. Your buyer's agreed price may differ."
      />
      <div className="v4-market-controls">
        <label className="field">
          {t("Market")}
          <select
            value={choice.market}
            onChange={(e) => choice.setMarket(e.target.value)}
          >
            {choice.markets.map((m) => (
              <option value={String(m.id)} key={String(m.id)}>
                {String(m.name)}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          {t("Price type")}
          <select value={type} onChange={(e) => setType(e.target.value)}>
            <option value="WHOLESALE">{t("Wholesale")}</option>
            <option value="RETAIL">{t("Retail")}</option>
          </select>
        </label>
      </div>
      {product ? (
        <>
          <Button variant="secondary" onClick={() => setQuery({})}>
            {t("All products")}
          </Button>
          <MarketDetail
            key={String(product.id) + choice.market + type}
            product={product}
            market={choice.market}
            type={type}
          />
        </>
      ) : (
        <>
          <p>
            {t("Latest available observation date")}:{" "}
            {date(available.data?.latestObservationDate)}
          </p>
          <ErrorPanel error={available.error} />
          {available.isLoading && <Loading />}
          <Field label="Search products" value={search} onChange={setSearch} />
          {!available.isLoading &&
            !(available.data?.items as Entity[] | undefined)?.length && (
              <Card title="Not enough information">
                <p>
                  {t(
                    "No recorded prices in this market. Choose another market.",
                  )}
                </p>
              </Card>
            )}
          <div className="v4-market-list">
            {((available.data?.items as Entity[]) || [])
              .filter((row) =>
                (String(row.productName) + " " + t(String(row.productName)))
                  .toLocaleLowerCase()
                  .includes(search.toLocaleLowerCase()),
              )
              .map((row) => (
                <PriceRow
                  key={String(row.productId)}
                  row={row}
                  choose={() => setQuery({ product: String(row.productId) })}
                />
              ))}
          </div>
        </>
      )}
      <Advanced title="Advanced Analysis">
        <ForecastingPage />
      </Advanced>
    </>
  );
}
function MarketDetail({
  product,
  market,
  type,
}: {
  product: Entity;
  market: string;
  type: string;
}) {
  const { t } = useLocale(),
    data = usePrice(String(product.id), market, type),
    command = useCommand();
  const [forecast, setForecast] = useState<Entity>();
  const price = forecast || data.forecast;
  return (
    <Card title={String(product.name)}>
      <ErrorPanel error={data.analysis.error || command.error} />
      {data.analysis.isLoading ? (
        <Loading />
      ) : (
        <>
          <div className="stats-grid">
            <Stat
              note=""
              title="Latest available price"
              value={amount(data.latest?.priceBdtPerKg)}
            />
            <Stat
              note=""
              title="Observation date"
              value={date(data.latest?.observed_on)}
            />
            <Stat
              note=""
              title="Future price estimate"
              value={amount(price?.predictedPriceBdtPerKg)}
            />
            <Stat
              note=""
              title="Forecast target date"
              value={date(price?.target_on || price?.targetOn)}
            />
          </div>
          <Badge value={data.provenance} />
          <p>
            {String(data.latest?.source || t("No recorded price"))} ·{" "}
            <Movement value={(data.analysis.data?.analysis as Entity)?.trend} />
          </p>
          {data.latest && String(data.latest.observed_on) !== today() && (
            <p className="notice">
              {t("Older observation. Check its date before making a decision.")}
            </p>
          )}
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
        </>
      )}
    </Card>
  );
}
