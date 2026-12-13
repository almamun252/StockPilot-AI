import { useApi } from "@/hooks/data";
import { params } from "@/api/client";
import { useLocale } from "@/i18n/provider";
export type Option = { id: string; label: string };
export const kindFor = (name: string) => {
  const key = name.toLowerCase().replace(/_/g, "");
  return key.includes("category")
    ? "category"
    : key.includes("product")
      ? "product"
      : key.includes("warehouse")
        ? "warehouse"
        : key.includes("unit")
          ? "unit"
          : key.includes("batch")
            ? "batch"
            : key.includes("request")
              ? "request"
              : key.includes("release")
                ? "release"
                : key.includes("invoice")
                  ? "invoice"
                  : key.includes("market")
                    ? "market"
                    : key.includes("forecast")
                      ? "forecast"
                      : key.includes("intent")
                        ? "intent"
                        : /owner|customer|operator|user|receivedby|releasedby|actor|manager|staff/.test(
                              key,
                            )
                          ? "person"
                          : null;
};
export const pathKind = (path: string) =>
  ({
    products: "product",
    "product-categories": "category",
    warehouses: "warehouse",
    "storage-units": "unit",
    users: "person",
    batches: "batch",
    "storage-requests": "request",
    releases: "release",
    invoices: "invoice",
    markets: "market",
    forecasts: "forecast",
    "sale-intents": "intent",
  })[path.split("?")[0].split("/").filter(Boolean).pop() || ""] || null;
export function useOptions(kind: string | null, q = "", page = 0) {
  const { language } = useLocale();
  const catalogKind = (
    {
      product: "products",
      category: "product-categories",
      market: "markets",
    } as Record<string, string>
  )[kind || ""];
  const result = useApi<unknown>(
    catalogKind
      ? "/v5/catalog/" + catalogKind + params({ q, page, size: 100 })
      : "/workspace/lookup" + params({ kind, q, page, size: 100 }),
    !!kind,
  );
  const source = result.data as
    | { items?: Record<string, unknown>[] }
    | undefined;
  const data = catalogKind
    ? (source?.items || []).map((r) => ({
        id: String(r.id),
        label: String(
          (language === "bn" && r.nameBn) || r.nameEn || r.name || "",
        ),
      }))
    : (result.data as Option[] | undefined);
  return { ...result, data };
}
export function FriendlyReference({
  value,
  kind,
}: {
  value: unknown;
  kind: string | null;
}) {
  const { t } = useLocale();
  const id = String(value || "");
  const lookup = useOptions(id ? kind : null, id);
  return (
    <span>
      {!id
        ? t("Unavailable")
        : lookup.data?.find((v) => v.id === id)?.label ||
          t(lookup.isLoading ? "Loading…" : "Record unavailable")}
    </span>
  );
}
export const receipt = (id: unknown) =>
  "SP-" +
  String(id || "")
    .slice(-6)
    .toUpperCase();
