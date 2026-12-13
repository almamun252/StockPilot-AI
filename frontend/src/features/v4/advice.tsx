import { ProductImage } from "@/features/v7/ProductImage";
import { MarketComparison } from "@/features/owned/products";
import { useState, useEffect } from "react";
import { useSearchParams } from "react-router-dom";
import { useLocale } from "@/i18n/provider";
import { useApi } from "@/hooks/data";
import {
  Card,
  PageHeading,
  ErrorPanel,
  Stat,
  Badge,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { GuideView } from "@/features/owned/shared";
import { Advanced, TextLink, useCommand } from "@/features/workspace/shared";
import { amount } from "@/utils/format";
import { ProductList } from "./products";
import {
  useStocks,
  useCatalog,
  stockName,
  useMarketChoice,
  PriceReference,
  Field,
  type Stock,
} from "./shared";
import type { Entity } from "@/types/api";
export function AdviceV4() {
  const [query, setQuery] = useSearchParams(),
    stocks = useStocks(),
    { t } = useLocale();
  const selected = stocks.data?.find(
    (s) => s.id === (query.get("stock") || query.get("batch")),
  );
  return (
    <>
      <PageHeading
        title="Smart Advice"
        description="Choose a product and ask a simple question."
      />
      {selected ? (
        <Questions
          key={selected.id}
          stock={selected}
          clear={() => setQuery({})}
        />
      ) : (
        <>
          <ProductList
            select={(stock) =>
              setQuery({ stock: stock.id, context: stock.context })
            }
          />
          {query.get("product") && (
            <p>
              {t("Choose your stored lot to include its costs and condition.")}
            </p>
          )}
        </>
      )}
    </>
  );
}
function Questions({ stock, clear }: { stock: Stock; clear: () => void }) {
  const { t, language } = useLocale(),
    catalog = useCatalog(),
    { market } = useMarketChoice(),
    command = useCommand();
  const type = stock.context === "OWNED" ? "OWNED" : "WAREHOUSE_BATCH",
    path = "/v3/guidance/" + type + "/" + stock.id;
  const history = useApi<Entity[]>(path);
  const [selected, setSelected] = useState<Entity>(),
    [question, setQuestion] = useState("");
  useEffect(() => {
    if (selected?.status !== "PENDING") return;
    const timer = setInterval(() => {
      void history.refetch().then((response) => {
        const row = response.data?.find((row) => row.id === selected.id);
        if (row && row.status !== "PENDING") setSelected(row);
      });
    }, 1500);
    return () => clearInterval(timer);
  }, [selected?.id, selected?.status]);
  return (
    <>
      <Card translateTitle={false} title={stockName(stock, catalog.products)}>
        <ProductImage productId={stock.product} className="v7-advice-image" />
        <p>{amount(stock.quantity, "kg")}</p>
        <Button variant="secondary" onClick={clear}>
          {t("Choose another product")}
        </Button>
        <PriceReference product={stock.product} market={market} />
      </Card>
      <Card title="What would you like to know?">
        <div className="v4-questions">
          {[
            ["TIMING", "When should I sell this product?"],
            ["CARE", "How should I care for this product?"],
            ["STORAGE_DURATION", "How long might I be able to store it?"],
            ["MARKET", "Which market may offer a better return?"],
            ["REDUCE_EXPENSES", "How can I reduce storage costs?"],
            ["ATTENTION", "What should I check about the product's condition?"],
          ]
            .filter(
              ([purpose]) =>
                stock.context === "OWNED" ||
                (purpose !== "TIMING" && purpose !== "MARKET"),
            )
            .map(([purpose, label]) => (
              <Button
                variant="secondary"
                key={purpose}
                disabled={command.pending}
                onClick={async () => {
                  setQuestion(purpose);
                  if (!["TIMING", "MARKET"].includes(purpose)) {
                    const result = await command.run<Entity>(path, {
                      language,
                      purpose,
                    });
                    if (result) setSelected(result);
                  }
                }}
              >
                {t(label)}
              </Button>
            ))}
        </div>
        <ErrorPanel error={command.error} />
        {command.pending && <p role="status">{t("Preparing advice…")}</p>}
        {selected && <GuideView data={selected} />}
        <TextLink to={"/sell?stock=" + stock.id + "&context=" + stock.context}>
          {t("Sell Product")}
        </TextLink>
      </Card>
      {question === "TIMING" && (
        <TimingQuestion stock={stock} market={market} />
      )}{" "}
      {question === "MARKET" && (
        <Card title="Which market may offer a better return?">
          <p>
            {t(
              "Compare recorded prices and your actual travel costs before choosing a market.",
            )}
          </p>
          <SpecificMarketComparison id={stock.id} />
        </Card>
      )}
      <Advanced title="Previously saved guidance">
        {history.data?.map((row) => (
          <GuideView key={String(row.id)} data={row} />
        ))}
        <ErrorPanel error={history.error} />
      </Advanced>
      <TextLink to="/settings/ai">{t("AI Settings")}</TextLink>
    </>
  );
}
function TimingQuestion({ stock, market }: { stock: Stock; market: string }) {
  const { t } = useLocale(),
    command = useCommand();
  const [transport, setTransport] = useState(""),
    [handling, setHandling] = useState(""),
    [other, setOther] = useState(""),
    [future, setFuture] = useState(""),
    [result, setResult] = useState<Entity>();
  return (
    <Card title="When should I sell this product?">
      <p>
        {t(
          "A comparison uses your recorded costs and available prices. It does not execute a sale.",
        )}
      </p>
      <label className="v4-check">
        <input
          type="checkbox"
          checked={transport === "0" && handling === "0" && other === "0"}
          onChange={(e) => {
            let v = e.target.checked ? "0" : "";
            setTransport(v);
            setHandling(v);
            setOther(v);
          }}
        />
        {t("I confirm there are no additional selling expenses")}
      </label>
      <Advanced title="Additional information">
        <Field
          label="Transport cost (BDT)"
          type="number"
          value={transport}
          onChange={setTransport}
        />
        <Field
          label="Handling cost (BDT)"
          type="number"
          value={handling}
          onChange={setHandling}
        />
        <Field
          label="Other selling expenses (BDT)"
          type="number"
          value={other}
          onChange={setOther}
        />
        <Field
          label="Additional future storage expense (BDT), if known"
          type="number"
          value={future}
          onChange={setFuture}
        />
      </Advanced>
      <Button
        disabled={command.pending || !market || Number(stock.quantity) <= 0}
        onClick={async () => {
          const response = await command.run<Entity>(
            "/v3/stocks/" + stock.id + "/projection",
            {
              marketId: market,
              quantityKg: stock.quantity,
              horizonDays: 7,
              transportBdt: transport || null,
              handlingBdt: handling || null,
              otherBdt: other || null,
              additionalStorageBdt: future || null,
            },
          );
          if (response) setResult(response);
        }}
      >
        {t("Compare selling now and later")}
      </Button>
      <ErrorPanel error={command.error} />
      {result && (
        <section role="status">
          <h2>{t(String(result.action))}</h2>
          <Badge value="Local rule-based advice" />
          <div className="stats-grid">
            <Stat
              note=""
              title="Sell now"
              value={amount(
                result.sellNowProfitBdt ??
                  (result.currentSale as Entity)?.potentialProfitBdt,
              )}
            />
            <Stat
              note=""
              title="Sell later"
              value={amount(
                result.sellLaterProfitBdt ??
                  (result.futureSale as Entity)?.potentialProfitBdt,
              )}
            />
          </div>
          <ul>
            {(
              (result.reasons as string[]) || [
                "Forecast prices and future expenses are uncertain; no guaranteed profit.",
              ]
            )
              .slice(0, 4)
              .map((text) => (
                <li key={text}>{t(text)}</li>
              ))}
          </ul>
          <TextLink to={"/sell?context=OWNED&stock=" + stock.id}>
            {t("Sell Product")}
          </TextLink>
        </section>
      )}
    </Card>
  );
}

function SpecificMarketComparison({ id }: { id: string }) {
  const data = useApi<Entity>("/v3/stocks/" + id);
  return (
    <>
      <ErrorPanel error={data.error} />
      {data.data && <MarketComparison stock={data.data} />}
    </>
  );
}
