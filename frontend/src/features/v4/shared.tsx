import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, params, rows } from "@/api/client";
import { useApi } from "@/hooks/data";
import { useSession, customer } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import { useDemo } from "@/features/demo/demo";
import { amount, date, today } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
import { Badge, ErrorPanel } from "@/components/common";
export const native = import.meta.env.VITE_STOCKPILOT_MOBILE === "true";
export type Stock = {
  id: string;
  product: string;
  name: string;
  place: string;
  quantity: string;
  context: "OWNED" | "BATCH";
  stored: string;
  row: Entity;
};
export function useStocks() {
  const { user } = useSession();
  return useQuery({
    queryKey: ["api", "v4-stock-cards", user?.id],
    retry: false,
    queryFn: async () => {
      const own: Stock[] = [];
      for (let page = 0; page < 500; page++) {
        const list = await api<Entity[]>("/v3/stocks?page=" + page);
        for (const row of list)
          own.push({
            id: String(row.id),
            product: String(row.product_id),
            name: String(row.product_name),
            place: String(row.storage_name),
            quantity: String(row.quantityKg),
            stored: String(row.stored_on),
            context: "OWNED",
            row,
          });
        if (native || list.length < 20) break;
      }
      if (customer(user!.role))
        for (let page = 0; page < 500; page++) {
          const result = await api<Page<Entity>>(
            "/batches" + params({ page, size: 100 }),
          );
          for (const row of rows(result))
            own.push({
              id: String(row.id),
              product: String(row.productId),
              name: "",
              place: "",
              quantity: String(row.remainingQuantityKg ?? row.remainingKg),
              stored: String(row.depositedAt),
              context: "BATCH",
              row,
            });
          if ((page + 1) * 100 >= result.total || rows(result).length < 100)
            break;
        }
      return own;
    },
    staleTime: 30000,
  });
}
export function useCatalog() {
  const products = useApi<Page<Entity>>("/products?size=100"),
    warehouses = useApi<Page<Entity>>("/warehouses?size=100");
  return { products: rows(products.data), warehouses: rows(warehouses.data) };
}
export function stockName(stock: Stock, products: Entity[]) {
  return (
    stock.name ||
    String(products.find((p) => p.id === stock.product)?.name || "")
  );
}
export function stockPlace(stock: Stock, warehouses: Entity[]) {
  return (
    stock.place ||
    String(warehouses.find((w) => w.id === stock.row.warehouseId)?.name || "")
  );
}
export function useMarketChoice() {
  const markets = useApi<Entity[]>("/markets?size=100");
  const [chosen, set] = useState(
    () => localStorage.getItem("stockpilot.market") || "",
  );
  const market = markets.data?.some((m) => m.id === chosen)
    ? chosen
    : String(markets.data?.[0]?.id || "");
  return {
    markets: markets.data || [],
    market,
    setMarket: (id: string) => {
      set(id);
      localStorage.setItem("stockpilot.market", id);
    },
  };
}
export function usePrice(product: string, market: string, type = "WHOLESALE") {
  const demo = useDemo(),
    provenance = demo.data?.enabled ? "SIMULATED" : "ACTUAL";
  const from = new Date(Date.parse(today() + "T00:00:00Z") - 179 * 86400000)
    .toISOString()
    .slice(0, 10);
  const analysis = useApi<Entity>(
    "/market-analysis" +
      params({
        productId: product,
        marketId: market,
        priceType: type,
        provenance,
        from,
        to: today(),
      }),
    !!product && !!market && !demo.isLoading,
  );
  const forecasts = useApi<Entity[]>(
    "/forecasts" +
      params({
        productId: product,
        marketId: market,
        priceType: type,
        provenance,
        size: 100,
      }),
    !!product && !!market && !demo.isLoading,
  );
  const series = (
    Array.isArray(analysis.data?.series) ? analysis.data.series : []
  ) as Entity[];
  return {
    analysis,
    series,
    latest: series.at(-1),
    forecast:
      forecasts.data?.find(
        (f) =>
          f.algorithm === "LINEAR_REGRESSION" && Number(f.horizon_days) === 7,
      ) || forecasts.data?.[0],
    provenance,
  };
}
export function PriceReference({
  product,
  market,
}: {
  product: string;
  market: string;
}) {
  const { t } = useLocale(),
    data = usePrice(product, market);
  return (
    <div className="v4-price-ref">
      <small>{t("Latest available price")}</small>
      <strong>
        {data.latest
          ? amount(data.latest.priceBdtPerKg) + " / " + t("kg")
          : t("Not enough information")}
      </strong>
      {data.latest && (
        <small>
          {date(data.latest.observed_on)} · {t(data.provenance)} ·{" "}
          {String(data.latest.source || t("Recorded observation"))}
          {String(data.latest.observed_on).slice(0, 10) !== today()
            ? " · " + t("Older observation")
            : ""}
        </small>
      )}
      <ErrorPanel error={data.analysis.error} />
    </div>
  );
}
export function Field({
  label,
  value,
  onChange,
  required = false,
  type = "text",
  step,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  required?: boolean;
  type?: string;
  step?: string;
}) {
  const { t } = useLocale();
  return (
    <label className="field">
      <span>{t(label)}</span>
      <input
        type={type}
        inputMode={type === "number" ? "decimal" : undefined}
        step={step || (type === "number" ? "0.001" : undefined)}
        min={type === "number" ? "0" : undefined}
        required={required}
        value={value}
        onChange={(e) => onChange(e.target.value)}
      />
    </label>
  );
}
export function ContextBadge({ stock }: { stock: Stock }) {
  return (
    <Badge
      value={
        stock.context === "BATCH"
          ? "Third-party warehouse"
          : stock.row.unit_id
            ? "Own warehouse"
            : "Personal storage"
      }
    />
  );
}
