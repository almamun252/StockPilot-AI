import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Boxes, Snowflake, Warehouse } from "lucide-react";
import { PageHeading } from "@/components/common";
import { FriendlyReference } from "@/components/lookup";
import { ActionForm, decimal, field, select } from "@/components/forms";
import { Advanced } from "@/features/workspace/shared";
import { useStocks } from "@/features/v4/shared";
import { params, rows } from "@/api/client";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { amount, date } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
import {
  active,
  Capacity,
  CropRow,
  EmptyWarehouse,
  includes,
  LoadState,
  Metrics,
  ownerId,
  productId,
  Status,
  text,
  unitId,
  usePeopleSearch,
  useProductNames,
  useWarehouse,
  useWarehouseRows,
  WarehouseSelector,
} from "./shared";

const inventoryViews = ["All Products", "Customer Products", "Own Products"];
export function WarehouseInventory() {
  const scope = useWarehouse(),
    { t } = useLocale();
  const records = useWarehouseRows(
    "/batches",
    { warehouseId: scope.id, status: "ACTIVE" },
    !!scope.id,
  );
  const summary = useApi<Entity[]>(
    "/inventory/summary" +
      params({ warehouseId: scope.id, status: "ACTIVE", group: "total" }),
    !!scope.id,
  );
  const [search, setSearch] = useState(""),
    [view, setView] = useState(inventoryViews[0]);
  const people = usePeopleSearch(search),
    products = useProductNames();
  const filter = (row: Entity) =>
    !search ||
    products.search(search, productId(row)) ||
    people.has(ownerId(row));
  const matching = (records.data || []).filter(filter);
  const customers =
    records.data && new Set(records.data.map(ownerId).filter(Boolean)).size;
  const showOwn = scope.owner && view !== "Customer Products";
  return (
    <section className="wh-page">
      <PageHeading title="Warehouse Inventory" description="" />
      <WarehouseSelector scope={scope} />
      {scope.id && (
        <section className="wh-summary">
          <Metrics
            values={[
              ["Customer stock", summary.data?.[0]?.quantityKg, "kg"],
              ...(scope.manager
                ? ([["Customers", customers, "count"]] as [
                    string,
                    unknown,
                    "count",
                  ][])
                : []),
            ]}
          />
        </section>
      )}
      <div className="wh-filter">
        <input
          type="search"
          className="wh-search"
          aria-label={t("Search product or customer")}
          placeholder={t("Search product or customer")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        {scope.owner && (
          <details>
            <summary>{t("Filters")}</summary>
            <div
              className="v7-chips"
              role="group"
              aria-label={t("Stock ownership")}
            >
              {inventoryViews.map((v) => (
                <button
                  key={v}
                  aria-pressed={view === v}
                  onClick={() => setView(v)}
                >
                  {t(v)}
                </button>
              ))}
            </div>
          </details>
        )}
      </div>
      <LoadState
        loading={records.isLoading || scope.workspace.isLoading}
        error={records.error || summary.error || scope.workspace.error}
      />
      {view !== "Own Products" && (
        <div className="wh-list">
          {matching.map((row) => (
            <InventoryRow
              key={row.id}
              row={row}
              product={products.find(productId(row))}
              warehouse={scope.id}
            />
          ))}
        </div>
      )}
      {showOwn && (
        <OwnInventory
          warehouse={scope.id}
          search={search}
          showEmpty={
            view === "Own Products" || (!matching.length && !records.isLoading)
          }
        />
      )}
      {!showOwn &&
        !matching.length &&
        !records.isLoading &&
        !scope.workspace.isLoading && (
          <EmptyWarehouse
            message={
              search
                ? "No matching records"
                : "No products have been stored here yet"
            }
            action="Receive Products"
            to={
              "/warehouse/tasks" +
              params({ queue: "receive", warehouseId: scope.id })
            }
          />
        )}
    </section>
  );
}
function OwnInventory({
  warehouse,
  search,
  showEmpty,
}: {
  warehouse: string;
  search: string;
  showEmpty: boolean;
}) {
  const stocks = useStocks(),
    products = useProductNames(),
    { t } = useLocale();
  const list = stocks.data?.filter(
    (stock) =>
      (stock.row.warehouse_id ?? stock.row.warehouseId) === warehouse &&
      Number(stock.quantity) > 0 &&
      (includes(search, stock.name, stock.place) ||
        products.search(search, stock.product)),
  );
  return (
    <>
      <LoadState loading={stocks.isLoading} error={stocks.error} />
      {!!list?.length && (
        <section className="wh-list">
          <h2>{t("Own Products")}</h2>
          {list.map((stock) => (
            <CropRow
              key={stock.id}
              row={{
                ...stock.row,
                productId: stock.product,
                depositedAt: stock.stored,
                remainingQuantityKg: stock.quantity,
                status: text(stock.row.condition),
              }}
              product={products.find(stock.product)}
              detail={"/product/OWNED/" + stock.id}
            >
              <span>{stock.place}</span>
            </CropRow>
          ))}
        </section>
      )}
      {showEmpty && list?.length === 0 && (
        <EmptyWarehouse
          message={
            search
              ? "No matching records"
              : "No products have been stored here yet"
          }
          action="Receive Products"
          to={
            "/warehouse/tasks" +
            params({ queue: "receive", warehouseId: warehouse })
          }
        />
      )}
    </>
  );
}
function InventoryRow({
  row,
  product,
  warehouse,
}: {
  row: Entity;
  product?: Entity;
  warehouse: string;
}) {
  const { t } = useLocale(),
    details = "/warehouse/batches/" + row.id;
  const inspections = useApi<Entity[]>(
    "/batches/" + row.id + "/quality-inspections",
    !!row.id,
  );
  const condition =
    inspections.data?.[0]?.condition ?? row.conditionAtReceipt ?? row.condition;
  return (
    <CropRow
      row={{ ...row, status: text(condition ?? row.status) }}
      product={product}
      detail={details}
    >
      <span>
        <FriendlyReference value={unitId(row)} kind="unit" />
      </span>
      <Link to={"/warehouse/quality/" + row.id}>{t("Inspect Quality")}</Link>
      <Link
        to={
          "/warehouse/tasks" +
          params({ queue: "release", warehouseId: warehouse, batch: row.id })
        }
      >
        {t("Release Products")}
      </Link>
    </CropRow>
  );
}
function BatchPage({ quality = false }: { quality?: boolean }) {
  const { id } = useParams(),
    products = useProductNames(),
    { t } = useLocale();
  const batch = useApi<Entity>("/batches/" + id, !!id),
    row = batch.data;
  const inspections = useApi<Entity[]>(
    "/batches/" + id + "/quality-inspections",
    !!row,
  );
  const risk = useApi<Entity>("/batches/" + id + "/risk", quality && !!row);
  const guidance = useApi<Entity[]>(
    "/v3/guidance/WAREHOUSE_BATCH/" + id,
    quality && !!row,
  );
  const savedTips = Array.isArray(
    guidance.data?.[0]?.guide && (guidance.data[0].guide as Entity).items,
  )
    ? (guidance.data![0].guide as { items: Entity[] }).items.slice(0, 3)
    : [];
  const latest = inspections.data?.[0],
    condition = latest?.condition ?? row?.conditionAtReceipt ?? row?.condition;
  return (
    <section className="wh-page">
      <Link
        className="wh-back"
        to={quality ? "/warehouse/tasks?queue=quality" : "/warehouse/inventory"}
      >
        ← {t(quality ? "Quality Inspection" : "Warehouse Inventory")}
      </Link>
      <PageHeading
        title={quality ? "Quality Inspection" : "Stored Product"}
        description=""
      />
      <LoadState
        loading={batch.isLoading || inspections.isLoading}
        error={batch.error || inspections.error}
      />
      {row && (
        <>
          <CropRow
            row={{ ...row, status: text(condition ?? row.status) }}
            product={products.find(productId(row))}
          >
            <span>
              <FriendlyReference value={unitId(row)} kind="unit" />
            </span>
            {!quality && (
              <Link to={"/warehouse/quality/" + id}>
                {t("Inspect Quality")}
              </Link>
            )}
          </CropRow>
          {quality &&
            (row.status === "ACTIVE" ||
              Number(row.remainingQuantityKg ?? row.remainingKg) > 0) && (
              <div className="actions">
                <ActionForm
                  title="Record inspection"
                  path={"/batches/" + id + "/quality-inspections"}
                  fields={[
                    select("condition", ["GOOD", "AT_RISK", "SPOILED"]),
                    decimal("temperatureCelsius"),
                    field("remainingShelfDays", { type: "integer", min: 0 }),
                    decimal("observedDamagedKg"),
                    field("reviewOn", { type: "date", required: false }),
                    field("notes", { type: "textarea" }),
                  ]}
                  compactReceipt
                />
                <ActionForm
                  title="Evaluate monitoring alerts"
                  path={"/batches/" + id + "/monitoring-check"}
                  omitBody
                  compactReceipt
                />
              </div>
            )}
          {quality && (risk.data || !!guidance.data?.length) && (
            <section className="card wh-context">
              <h2>{t("Storage risk")}</h2>
              {risk.data && (
                <>
                  <Status value={risk.data.level ?? risk.data.risk ?? risk.data.condition} />
                  {Array.isArray(risk.data.reasons) && (
                    <ul>
                      {risk.data.reasons.map((reason) => (
                        <li key={String(reason)}>{t(String(reason))}</li>
                      ))}
                    </ul>
                  )}
                </>
              )}
              {!!savedTips.length && (
                <>
                  <h3>{t("Saved care guidance")}</h3>
                  <p>
                    {t(
                      "Unverified AI suggestions. Not a food-safety assessment.",
                    )}
                  </p>
                  <ul>
                    {savedTips.map((item, i) => (
                      <li key={i}>{text(item.text)}</li>
                    ))}
                  </ul>
                </>
              )}
            </section>
          )}
          <section>
            <h2>{t("Quality inspection history")}</h2>
            <div className="wh-list">
              {inspections.data?.map((inspection, i) => (
                <article className="wh-line" key={inspection.id ?? i}>
                  <div>
                    <strong>
                      {date(inspection.inspectedAt ?? inspection.inspected_at)}
                    </strong>
                    <small>{text(inspection.notes)}</small>
                  </div>
                  <div>
                    <Status value={inspection.condition} />
                    <small>
                      {amount(
                        inspection.observedDamagedKg ??
                          inspection.observed_damaged_kg,
                        "kg",
                      )}
                    </small>
                  </div>
                </article>
              ))}
            </div>
            {inspections.data?.length === 0 && (
              <EmptyWarehouse message="No quality inspections recorded" />
            )}
          </section>
        </>
      )}
    </section>
  );
}
export const WarehouseBatchDetail = () => <BatchPage />;
export const WarehouseQuality = () => <BatchPage quality />;
function FacilityCard({ row }: { row: Entity }) {
  const { t } = useLocale(),
    details = useApi<Entity>("/warehouses/" + row.id, !!row.id);
  return (
    <article className="card wh-facility">
      <header>
        <Warehouse />
        <Link to={"/warehouse/facilities/" + row.id}>{text(row.name)}</Link>
        <Status value={active(row.active) ? "ACTIVE" : "INACTIVE"} />
      </header>
      <p>{text(row.location)}</p>
      <LoadState loading={details.isLoading} error={details.error} />
      <Capacity row={details.data} />
      <Link to={"/warehouse/facilities/" + row.id}>{t("View Details")}</Link>
    </article>
  );
}
export function WarehouseFacilities() {
  const scope = useWarehouse(),
    { t } = useLocale(),
    [search, setSearch] = useState("");
  const found = scope.assigned.filter((row) =>
    includes(search, row.name, row.location),
  );
  return (
    <section className="wh-page">
      <PageHeading title="Warehouses" description="" />
      <input
        type="search"
        className="wh-search"
        aria-label={t("Search warehouses")}
        placeholder={t("Search warehouses")}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      <LoadState
        loading={scope.workspace.isLoading}
        error={scope.workspace.error}
      />
      <div className="wh-facilities">
        {found.map((row) => (
          <FacilityCard row={row} key={row.id} />
        ))}
      </div>
      {!scope.workspace.isLoading &&
        !scope.workspace.error &&
        !found.length && (
          <EmptyWarehouse
            message={
              search
                ? "No matching records"
                : "No warehouse is assigned to your account"
            }
          />
        )}
      <Link className="wh-back" to="/warehouse/inventory">
        {t("Warehouse Inventory")}
      </Link>
    </section>
  );
}
export function WarehouseFacilityDetail() {
  const { id } = useParams(),
    scope = useWarehouse(),
    { t } = useLocale();
  const row = scope.assigned.find((w) => w.id === id);
  const details = useApi<Entity>("/warehouses/" + id, !!row),
    units = useApi<Page<Entity>>(
      "/warehouses/" + id + "/storage-units?size=100",
      !!row,
    );
  const owner = scope.owned.some((w) => w.id === id);
  return (
    <section className="wh-page">
      <Link className="wh-back" to="/warehouse/facilities">
        ← {t("Warehouses")}
      </Link>
      <LoadState
        loading={
          scope.workspace.isLoading || details.isLoading || units.isLoading
        }
        error={scope.workspace.error || details.error || units.error}
      />
      {!row && !scope.workspace.isLoading && (
        <EmptyWarehouse message="This warehouse is unavailable to your account" />
      )}
      {row && (
        <>
          <header className="wh-greeting">
            <h1>{text(row.name)}</h1>
            <p>
              {text(row.location)} ·{" "}
              <Status value={active(row.active) ? "ACTIVE" : "INACTIVE"} />
            </p>
          </header>
          <section className="wh-summary">
            <Capacity row={details.data} />
          </section>
          <div className="actions">
            <Link to={"/warehouse/inventory" + params({ warehouseId: id })}>
              {t("Warehouse Inventory")}
            </Link>
            {owner && (
              <Link
                to={
                  "/warehouse-business/advanced" + params({ warehouseId: id })
                }
              >
                {t("Manage storage units")}
              </Link>
            )}
            {scope.manager && (
              <Link to={"/units" + params({ warehouseId: id })}>
                {t("Storage rates")}
              </Link>
            )}
          </div>
          <h2>{t("Storage Units")}</h2>
          <div className="wh-facilities">
            {rows(units.data).map((unit) => {
              const type = text(unit.storageType ?? unit.type);
              const Icon = /COLD|FROZEN|CHILL/.test(type) ? Snowflake : Boxes;
              return (
                <article className="card wh-facility" key={unit.id}>
                  <header>
                    <Icon />
                    <strong>{text(unit.name ?? unit.code)}</strong>
                    <Status
                      value={active(unit.active) ? "ACTIVE" : "INACTIVE"}
                    />
                  </header>
                  <p>{t(type || "Unavailable")}</p>
                  <Capacity row={unit} />
                  {(unit.minimumCelsius != null ||
                    unit.maximumCelsius != null) && (
                    <Advanced title="Storage conditions">
                      <p>
                        {amount(unit.minimumCelsius, "°C")} –{" "}
                        {amount(unit.maximumCelsius, "°C")}
                      </p>
                    </Advanced>
                  )}
                </article>
              );
            })}
          </div>
          {units.data && !rows(units.data).length && (
            <EmptyWarehouse message="No storage units configured" />
          )}
        </>
      )}
    </section>
  );
}
