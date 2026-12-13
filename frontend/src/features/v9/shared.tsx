import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { ChevronRight, PackageOpen, Warehouse } from "lucide-react";
import { api, params, rows } from "@/api/client";
import { FriendlyReference, useOptions } from "@/components/lookup";
import { ErrorPanel, Loading } from "@/components/common";
import { Button } from "@/components/ui/button";
import { useSession } from "@/features/auth/session";
import { useOwnedWorkspace } from "@/features/owned/shared";
import { ProductImage } from "@/features/v7/ProductImage";
import { displayName } from "@/features/v5/names";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { amount, date } from "@/utils/format";
import type { Entity, Page } from "@/types/api";

export const routeFor = {
  new: "New Requests",
  receive: "Receive Products",
  release: "Release Products",
  quality: "Quality Inspection",
} as const;
export type TaskKind = keyof typeof routeFor;
export const text = (v: unknown) => String(v ?? "");
export const productId = (r: Entity) => text(r.productId ?? r.product_id);
export const ownerId = (r: Entity) =>
  text(r.ownerId ?? r.owner_id ?? r.customerId);
export const warehouseId = (r: Entity) => text(r.warehouseId ?? r.warehouse_id);
export const batchId = (r: Entity) => text(r.batchId ?? r.batch_id);
export const unitId = (r: Entity) =>
  text(r.unitId ?? r.unit_id ?? r.storageUnitId);
export const remaining = (r: Entity) =>
  r.remainingQuantityKg ?? r.remainingKg ?? r.quantityKg;
export const when = (r: Entity) =>
  r.submittedAt ??
  r.submitted_at ??
  r.requestedAt ??
  r.requested_at ??
  r.depositedAt ??
  r.deposited_at;
export const quantity = (r: Entity) => r.quantityKg ?? r.requestedQuantityKg;
export const includes = (query: string, ...terms: unknown[]) =>
  terms
    .map(text)
    .join(" ")
    .toLocaleLowerCase()
    .includes(query.trim().toLocaleLowerCase());
export const active = (value: unknown) =>
  value !== false && value !== 0 && value !== "0";

export function useWarehouse() {
  const { user } = useSession(),
    workspace = useOwnedWorkspace(),
    [query, setQuery] = useSearchParams();
  const assigned = workspace.data?.assignedWarehouses || [];
  const owned = workspace.data?.warehouses || [];
  const selection = query.get("warehouseId");
  const selected =
    assigned.find((row) => row.id === selection) ||
    assigned.find((row) =>
      owned.some((warehouse) => warehouse.id === row.id),
    ) ||
    assigned[0];
  const id = text(selected?.id),
    manager = user?.role === "WAREHOUSE_MANAGER";
  return {
    workspace,
    assigned,
    owned,
    selected,
    id,
    manager,
    owner: owned.some((row) => row.id === id),
    query,
    setQuery,
    choose: (value: string) =>
      setQuery((old) => {
        const next = new URLSearchParams(old);
        next.set("warehouseId", value);
        next.delete("batch");
        next.delete("record");
        return next;
      }),
    name: (value: unknown) =>
      text(assigned.find((row) => row.id === value)?.name),
  };
}
export function useWarehouseRows(
  path: string,
  filter: Record<string, unknown>,
  enabled = true,
) {
  return useQuery({
    queryKey: ["api", "v9", path, filter],
    enabled,
    retry: false,
    staleTime: 30000,
    queryFn: async ({ signal }) => {
      const all: Entity[] = [];
      for (let page = 0; ; page++) {
        const response = await api<Page<Entity> | Entity[]>(
          path + params({ ...filter, page, size: 100 }),
          { signal },
        );
        const list = rows(response);
        if (Array.isArray(response) && page > 0 && list[0]?.id === all[0]?.id)
          return all;
        all.push(...list);
        if (
          list.length !== 100 ||
          (!Array.isArray(response) && all.length >= response.total)
        )
          return all;
      }
    },
  });
}
export function useProductNames() {
  const { language } = useLocale();
  const products = useApi<Page<Entity>>("/v5/catalog/products?size=100");
  const find = (id: unknown) => products.data?.items.find((p) => p.id === id);
  return {
    items: products.data?.items || [],
    find,
    name: (id: unknown) => displayName(find(id) || {}, language),
    search: (query: string, id: unknown) => {
      const p = find(id);
      return includes(query, p?.name, p?.nameEn, p?.nameBn);
    },
  };
}
export function usePeopleSearch(query: string) {
  const result = useOptions(query.trim() ? "person" : null, query.trim());
  return new Set(result.data?.map((person) => person.id));
}
export function WarehousePerson({ id }: { id: string }) {
  const { t } = useLocale();
  const lookup = useOptions(id ? "person" : null, id);
  const label = lookup.data
    ?.find((person) => person.id === id)
    ?.label.split(" · ")[0];
  return label || t(lookup.isLoading ? "Loading…" : "Unavailable");
}
export function WarehouseSelector({
  scope,
}: {
  scope: ReturnType<typeof useWarehouse>;
}) {
  const { t } = useLocale(),
    [search, setSearch] = useState("");
  if (!scope.assigned.length) return null;
  if (scope.assigned.length === 1)
    return (
      <p className="wh-selected">
        <Warehouse size={16} /> {text(scope.selected?.name)}
      </p>
    );
  return (
    <details className="wh-select card">
      <summary>
        <Warehouse size={17} />{" "}
        {text(scope.selected?.name) || t("Select warehouse")}{" "}
        <ChevronRight size={15} />
      </summary>
      <input
        className="wh-search"
        aria-label={t("Search warehouses")}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
        placeholder={t("Search warehouses")}
      />
      <select
        aria-label={t("Warehouse")}
        value={scope.id}
        onChange={(e) => scope.choose(e.target.value)}
      >
        {scope.assigned
          .filter(
            (w) => w.id === scope.id || includes(search, w.name, w.location),
          )
          .map((w) => (
            <option key={w.id} value={w.id}>
              {text(w.name)}
            </option>
          ))}
      </select>
    </details>
  );
}
export function EmptyWarehouse({
  message,
  action,
  to,
}: {
  message: string;
  action?: string;
  to?: string;
}) {
  const { t } = useLocale();
  return (
    <div className="v7-empty wh-empty">
      <PackageOpen size={29} aria-hidden />
      <p>{t(message)}</p>
      {action && to && (
        <Button asChild variant="secondary">
          <Link to={to}>{t(action)}</Link>
        </Button>
      )}
    </div>
  );
}
export function LoadState({
  loading,
  error,
}: {
  loading: boolean;
  error: unknown;
}) {
  return (
    <>
      <ErrorPanel error={error} />
      {loading && <Loading />}
    </>
  );
}
export function Status({ value, label }: { value: unknown; label?: string }) {
  const { t } = useLocale();
  const state = text(value);
  const key = label || (state === "REVIEW_REQUIRED" ? "Review required" : state) || "Unavailable";
  return (
    <span className="wh-status" data-state={state}>
      {t(key)}
    </span>
  );
}
export function Metrics({
  values,
}: {
  values: [string, unknown, "kg" | "money" | "count"][];
}) {
  const { t, language } = useLocale();
  return (
    <dl className="wh-metrics">
      {values.map(([label, value, kind]) => (
        <div key={label}>
          <dt>{t(label)}</dt>
          <dd>
            {kind === "count"
              ? value == null
                ? t("Unavailable")
                : new Intl.NumberFormat(
                    language === "bn" ? "bn-BD" : "en-BD",
                  ).format(Number(value))
              : amount(value, kind === "kg" ? "kg" : "BDT")}
          </dd>
        </div>
      ))}
    </dl>
  );
}
export function Capacity({ row }: { row?: Entity }) {
  const { t } = useLocale();
  const total = row?.capacityKg,
    used = row?.occupiedCapacityKg ?? row?.occupiedKg;
  return (
    <>
      <Metrics
        values={[
          ["Total capacity", total, "kg"],
          ["Occupied capacity", used, "kg"],
          [
            "Available capacity",
            row?.availableCapacityKg ?? row?.availableKg,
            "kg",
          ],
        ]}
      />
      {Number(total) > 0 && used != null && (
        <progress
          max={Number(total)}
          value={Number(used)}
          aria-label={t("Capacity utilization")}
        />
      )}
    </>
  );
}
export function CropRow({
  row,
  product,
  detail,
  status,
  children,
}: {
  row: Entity;
  product?: Entity;
  detail?: string;
  status?: string;
  children?: React.ReactNode;
}) {
  const { t, language } = useLocale(),
    id = productId(row);
  const title = product
    ? displayName(product, language)
    : text(row.productName);
  const content = (
    <>
      <ProductImage product={product} productId={id} />
      <span className="wh-row-title">
        <strong>
          {title || <FriendlyReference kind="product" value={id} />}
        </strong>
        <small>
          <WarehousePerson id={ownerId(row)} /> · {date(when(row))}
        </small>
      </span>
      <span className="wh-row-end">
        <strong>
          {amount(
            row.remainingQuantityKg ?? row.remainingKg ?? quantity(row),
            "kg",
          )}
        </strong>
        <Status value={row.status} label={status} />
      </span>
      {detail && <ChevronRight size={15} aria-label={t("View Details")} />}
    </>
  );
  return (
    <article className="wh-row">
      {detail ? (
        <Link className="wh-row-main" to={detail}>
          {content}
        </Link>
      ) : (
        <div className="wh-row-main">{content}</div>
      )}
      {children && <div className="wh-row-actions">{children}</div>}
    </article>
  );
}
