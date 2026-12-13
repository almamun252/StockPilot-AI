import { useSession } from "@/features/auth/session";
import { useState } from "react";
import { Link } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import {
  Card,
  Badge,
  ErrorPanel,
  Details,
  Loading,
  Stat,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { useCommand, Advanced, TextLink } from "@/features/workspace/shared";
import { amount, date } from "@/utils/format";
import type { Entity } from "@/types/api";
export function useOwnedWorkspace() {
  return useApi<{ warehouses: Entity[]; assignedWarehouses?: Entity[] }>("/v3/workspace", !["MARKET_ADMIN","MARKET_REPRESENTATIVE"].includes(useSession().user?.role || ""));
}
export function GuideView({ data }: { data: Entity }) {
  const { t } = useLocale();
  const guide = data.guide as Entity | undefined;
  return (
    <section className="care-guide" aria-live="polite">
      <Badge value={data.status === "GENERATED" ? "Gemini suggestions" : data.status === "PENDING" ? "Preparing advice…" : "Advice unavailable"} />
      <p className="muted">
        {t("Unverified AI suggestions. Not a food-safety assessment.")} ·{" "}
        {date(data.generatedAt)}
      </p>
      {guide ? (
        <>
          <p>
            <strong>{t("Storage duration")}: </strong>
            {guide.duration === "UNAVAILABLE"
              ? t("A reliable specific duration is unavailable.")
              : String(guide.duration)}
          </p>
          <ul>
            {((guide.items as Entity[]) || []).slice(0,5).map((item, index) => (
              <li key={index}>
                <strong>{t(String(item.topic))}: </strong>
                {String(item.text)}
              </li>
            ))}
          </ul>
          <Advanced title="More guidance">{((guide.items as Entity[]) || []).slice(5).map((item,index)=><p key={index}>{String(item.text)}</p>)}</Advanced>
          <div className="notice">
            {((guide.uncertainty as string[]) || []).map((note, index) => (
              <p key={index}>{t(note)}</p>
            ))}
          </div>
        </>
      ) : (
        <p>
          {t(
            data.status === "PENDING"
              ? "Guidance is being generated. Check history shortly."
              : "AI care is unavailable. Your inventory and financial tools still work. No validated local care rules are configured.",
          )}
        </p>
      )}
      <Advanced title="Context and source">
        <Details
          data={{
            provider: data.providerSource,
            language: data.language,
            context: data.context,
          }}
        />
      </Advanced>
    </section>
  );
}
export function CarePanel({
  type,
  id,
  projectionId,
  initial,
}: {
  type: string;
  id: string;
  projectionId?: string;
  initial?: Entity;
}) {
  const { t, language } = useLocale();
  const history = useApi<Entity[]>(`/v3/guidance/${type}/${id}`);
  const command = useCommand();
  const [selected, setSelected] = useState<Entity | undefined>(initial);
  const business = type === "BUSINESS";
  const questions =
    type === "STORAGE_COMPARISON"
      ? [["STORAGE_COMPARISON", "Explain these storage choices"]]
      : business
        ? [
            ["UNDERUSED", "Which storage units are underused?"],
            ["ATTENTION", "Which products need attention?"],
            ["EXPENSES", "Where are my major recorded expenses?"],
            ["OPERATIONS", "How can I improve warehouse operations?"],
            ["INVOICES", "Which invoices require follow-up?"],
            ["PERFORMANCE", "How is my warehouse performing?"],
          ]
        : [
            ["STORAGE_DURATION", "How long might I store this product?"],
            ["CARE", "How should I care for this product?"],
            ["ATTENTION", "Does this product need attention?"],
            ["REDUCE_EXPENSES", "How can I reduce storage expenses?"],
          ];
  return (
    <Card
      title={
        business ? "Warehouse Business Assistant" : "Product Care Assistant"
      }
    >
      <p>
        {t(
          "Generate only when you choose. Previously saved guidance remains available offline.",
        )}
      </p>
      <div className="quick-questions">
        {questions.map(([purpose, label]) => (
          <Button
            key={purpose}
            variant="secondary"
            disabled={command.pending}
            onClick={async () => {
              const result = await command.run<Entity>(
                `/v3/guidance/${type}/${id}`,
                { purpose, language },
              );
              if (result) setSelected(result);
            }}
          >
            {t(label)}
          </Button>
        ))}
        {projectionId && (
          <Button
            disabled={command.pending}
            onClick={async () => {
              const result = await command.run<Entity>(
                `/v3/guidance/${type}/${id}`,
                { purpose: "SELL_TIMING", language, projectionId },
              );
              if (result) setSelected(result);
            }}
          >
            {t("Explain this Java comparison")}
          </Button>
        )}
      </div>
      {type === "OWNED" && (
        <div className="actions">
          <TextLink to={"/owned/" + id + "#sell-comparison"}>
            {t("When should I consider selling?")}
          </TextLink>
          <TextLink to={"/owned/" + id + "#market-comparison"}>
            {t("Which available market may be better?")}
          </TextLink>
        </div>
      )}
      {command.pending && <Loading />}
      <ErrorPanel error={command.error} />
      {(selected || history.data?.[0]) && (
        <GuideView data={selected || history.data![0]} />
      )}
      <Advanced title="Previous guidance">
        <ul className="history-list">
          {history.data?.map((row) => (
            <li key={String(row.id)}>
              <Button variant="ghost" onClick={() => setSelected(row)}>
                {date(row.generatedAt)} · {t(String(row.purpose))} ·{" "}
                {t(String(row.status))}
              </Button>
            </li>
          ))}
        </ul>
        <ErrorPanel error={history.error} />
      </Advanced>
      <Link className="text-link" to="/settings/ai">
        {t("AI Settings")}
      </Link>
    </Card>
  );
}
export function OwnedStockCards() {
  const { t } = useLocale();
  const [page, setPage] = useState(0);
  const stocks = useApi<Entity[]>("/v3/stocks?page=" + page);
  return (
    <>
      <div className="page-heading">
        <div>
          <h2>{t("Personal & Own Storage")}</h2>
          <p>
            {t(
              "Your directly managed products. Registered warehouse products keep their approval and release workflow.",
            )}
          </p>
        </div>
        <TextLink to="/add-products">{t("Add Products")}</TextLink>
      </div>
      <ErrorPanel error={stocks.error} />
      <div className="product-grid">
        {stocks.data?.map((stock) => (
          <article className="card owned-stock-card" key={String(stock.id)}>
            <Badge value={stock.storageContext} />
            <h2>{String(stock.product_name)}</h2>
            <p>{String(stock.storage_name)}</p>
            <strong className="product-quantity">
              {amount(stock.quantityKg, "kg")}
            </strong>
            <p>
              {String(stock.daysStored)} {t("days stored")}
            </p>
            <div className="actions">
              <TextLink to={"/owned/" + stock.id}>
                {t("Care, markets & selling")}
              </TextLink>
              <TextLink to={"/owned/" + stock.id + "#record-sale"}>
                {t("Record direct sale")}
              </TextLink>
            </div>
          </article>
        ))}
      </div>
      {stocks.data?.length === 0 && (
        <Card>
          <p>
            {t(
              "No directly managed products yet. Add a product to your own storage.",
            )}
          </p>
        </Card>
      )}
      <div className="actions">
        <Button
          variant="ghost"
          disabled={!page}
          onClick={() => setPage(page - 1)}
        >
          {t("Previous")}
        </Button>
        <Button
          variant="ghost"
          disabled={(stocks.data?.length || 0) < 20}
          onClick={() => setPage(page + 1)}
        >
          {t("Next")}
        </Button>
        <TextLink to="/storage-locations">{t("My Storage Locations")}</TextLink>
        <TextLink to="/my-products">
          {t("Registered warehouse products")}
        </TextLink>
      </div>
    </>
  );
}

export function OwnedProductSummary() {
  const { t } = useLocale();
  const summary = useApi<Entity>("/v3/product-summary");
  return (
    <Card title="Personal & Own Storage">
      <div className="stats-grid">
        <Stat
          title="Remaining stock"
          value={amount(summary.data?.remainingQuantityKg, "kg")}
          note={t("Directly managed products only")}
        />
        <Stat
          title="Remaining recorded investment"
          value={amount(summary.data?.remainingInvestmentBdt)}
          note={t("Recorded costs; unknown expenses stay incomplete")}
        />
        <Stat
          title="Sales revenue"
          value={amount(summary.data?.salesRevenueBdt)}
          note={t("Direct sales only")}
        />
        <Stat
          title="Realized profit or loss"
          value={amount(summary.data?.realizedProfitBdt)}
          note={t("Incomplete sale costs keep total profit unknown")}
        />
      </div>
      <ErrorPanel error={summary.error} />
    </Card>
  );
}
