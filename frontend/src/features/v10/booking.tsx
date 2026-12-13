import { focusField } from "@/hooks/validation";
import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { Warehouse, SlidersHorizontal } from "lucide-react";
import { useQueries } from "@tanstack/react-query";
import { api, params, rows } from "@/api/client";
import { Button } from "@/components/ui/button";
import { FriendlyReference, receipt } from "@/components/lookup";
import { ActionForm, decimal, field, select } from "@/components/forms";
import { ErrorPanel, PageHeading } from "@/components/common";
import { feedback } from "@/api/feedback";
import { useSession } from "@/features/auth/session";
import { useCatalog, useStocks, Field } from "@/features/v4/shared";
import { ProductImage } from "@/features/v7/ProductImage";
import { Advanced, Steps, useCommand } from "@/features/workspace/shared";
import {
  CropRow,
  EmptyWarehouse,
  includes,
  LoadState,
  Metrics,
  productId,
  Status,
  text,
  warehouseId,
  useProductNames,
  useWarehouseRows,
} from "@/features/v9/shared";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { amount, date, today } from "@/utils/format";
import type { Entity, Page } from "@/types/api";

const endpoint = "/v10/bookings";
const types = ["GENERAL", "COLD", "REFRIGERATED", "VENTILATED"];
const bookingFields = [
  "arrivalOn",
  "durationDays",
  "quantityKg",
  "storageType",
];
export const bookingPath = (id: unknown) => endpoint + "/" + id;
export const asEntity = (value: unknown) =>
  value && typeof value === "object" ? (value as Entity) : {};
const activeApplication = (row: Entity) =>
  ["SUBMITTED", "APPROVED"].includes(text(row.status));
const extraDays = [15, 30, 60, 90];
function collection(arrival: string, days: number) {
  if (!arrival || !Number.isInteger(days) || days < 1 || days > 3650) return "";
  const value = new Date(arrival + "T12:00:00Z");
  if (Number.isNaN(value.valueOf())) return "";
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}
function Rate({ quote }: { quote?: Entity }) {
  const { t } = useLocale();
  return (
    <span>
      {quote?.rateBdt == null
        ? t("Rate unavailable")
        : amount(quote.rateBdt) +
          " " +
          t(
            quote.billingPeriod === "MONTHLY_30_DAY"
              ? "per kg per 30 days"
              : "per kg per day",
          )}
    </span>
  );
}
function Estimate({ quote }: { quote?: Entity }) {
  const { t } = useLocale();
  return (
    <section className="card v10-stack">
      <h2>{t("Booking estimate")}</h2>
      <Rate quote={quote} />
      <Metrics
        values={[
          ["Estimated storage charge", quote?.estimatedStorageBdt, "money"],
          ["Estimated total", quote?.estimatedTotalBdt, "money"],
        ]}
      />
      <small>
        {t(
          "The estimate covers storage. The physical deposit starts billing at the applicable rate.",
        )}
      </small>
    </section>
  );
}
function FacilityChoices({
  product,
  quantity,
  arrival,
  days,
  selected,
  onPick,
}: {
  product: string;
  quantity: string;
  arrival: string;
  days: number;
  selected?: Entity;
  onPick: (warehouse: Entity, unit: Entity) => void;
}) {
  const { t } = useLocale(),
    catalog = useCatalog();
  const [search, setSearch] = useState(""),
    [type, setType] = useState(""),
    [sort, setSort] = useState(""),
    [detail, setDetail] = useState("");
  const warehouses = catalog.warehouses.filter(
    (row) => row.active !== false && includes(search, row.name, row.location),
  );
  const valid =
    !!product && Number(quantity) > 0 && !!collection(arrival, days);
  const queries = useQueries({
    queries: warehouses.map((warehouse) => {
      const path =
        endpoint +
        "/options" +
        params({
          productId: product,
          warehouseId: warehouse.id,
          quantityKg: quantity,
          arrivalOn: arrival,
          durationDays: days,
        });
      return {
        queryKey: ["api", path],
        queryFn: ({ signal }: { signal: AbortSignal }) =>
          api<Entity[]>(path, { signal }),
        enabled: valid,
        staleTime: 30000,
        retry: false,
      };
    }),
  });
  const cards = warehouses
    .map((warehouse, index) => {
      const options = (queries[index].data || []).filter(
        (row) => !type || row.storageType === type,
      );
      const compatible = options.filter((row) => row.canFit === true);
      const eligible =
        compatible.find((row) => row.rateBdt != null) ?? compatible[0];
      return { warehouse, options, eligible, query: queries[index] };
    })
    .filter((card) => !type || card.options.length || card.query.isLoading);
  if (sort === "capacity")
    cards.sort(
      (a, b) =>
        Number(b.eligible?.availableKg || 0) -
        Number(a.eligible?.availableKg || 0),
    );
  if (sort === "rate")
    cards.sort(
      (a, b) =>
        Number(a.eligible?.estimatedTotalBdt ?? Infinity) -
        Number(b.eligible?.estimatedTotalBdt ?? Infinity),
    );
  return (
    <div className="v10-stack">
      <div className="v10-filter">
        <input
          type="search"
          className="wh-search"
          placeholder={t("Search warehouses")}
          aria-label={t("Search warehouses")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <details>
          <summary>
            <SlidersHorizontal size={16} />
            {t("Filters")}
          </summary>
          <div className="v10-stack">
            <label>
              {t("Storage type")}
              <select value={type} onChange={(e) => setType(e.target.value)}>
                <option value="">{t("All storage types")}</option>
                {types.map((item) => (
                  <option value={item} key={item}>
                    {t(item)}
                  </option>
                ))}
              </select>
            </label>
            <label>
              {t("Sort warehouses")}
              <select value={sort} onChange={(e) => setSort(e.target.value)}>
                <option value="">{t("Name")}</option>
                <option value="rate">{t("Estimated total")}</option>
                <option value="capacity">{t("Available capacity")}</option>
              </select>
            </label>
          </div>
        </details>
      </div>
      <div className="wh-facilities">
        {cards.map(({ warehouse, options, eligible, query }) => (
          <article className="card v10-stack v10-facility" key={warehouse.id}>
            <header>
              <Warehouse size={23} />
              <div>
                <h2>{text(warehouse.name)}</h2>
                <small>{text(warehouse.location)}</small>
              </div>
              <Status value="ACTIVE" />
            </header>
            <LoadState loading={query.isLoading} error={query.error} />
            {eligible ? (
              <>
                <p>
                  {t(text(eligible.storageType))} ·{" "}
                  {amount(eligible.availableKg, "kg")} {t("available")}
                </p>
                <Rate quote={eligible} />
              </>
            ) : (
              !query.isLoading &&
              !query.error && (
                <p>{t("No compatible unit can fit this quantity")}</p>
              )
            )}
            <div className="actions">
              {eligible && (
                <Button
                  type="button"
                  variant={
                    selected?.id === warehouse.id ? "secondary" : "default"
                  }
                  onClick={() => onPick(warehouse, eligible)}
                >
                  {t(
                    selected?.id === warehouse.id
                      ? "Selected warehouse"
                      : "Select Warehouse",
                  )}
                </Button>
              )}
              {options.length > 0 && (
                <Button
                  type="button"
                  variant="ghost"
                  aria-expanded={detail === warehouse.id}
                  onClick={() =>
                    setDetail(detail === warehouse.id ? "" : text(warehouse.id))
                  }
                >
                  {t("View storage units")}
                </Button>
              )}
            </div>
            {detail === warehouse.id && (
              <div className="wh-list">
                {options.map((unit) => (
                  <div className="wh-line" key={text(unit.unitId)}>
                    <span>
                      <strong>{text(unit.unitName)}</strong>
                      <small>
                        {t(text(unit.storageType))} ·{" "}
                        {amount(unit.availableKg, "kg")} · <Rate quote={unit} />
                      </small>
                    </span>
                    {unit.canFit === true && (
                      <button
                        type="button"
                        onClick={() => onPick(warehouse, unit)}
                      >
                        {t("Select")}
                      </button>
                    )}
                  </div>
                ))}
              </div>
            )}
          </article>
        ))}
      </div>
      {!cards.length && <EmptyWarehouse message="No matching warehouses" />}
    </div>
  );
}

export function BookingWizard() {
  const { t, language } = useLocale(),
    { user } = useSession(),
    [query] = useSearchParams(),
    products = useProductNames(),
    stocks = useStocks(),
    command = useCommand();
  const [step, setStep] = useState(0),
    [mode, setMode] = useState(query.get("stock") ? "existing" : "new");
  const [stockId, setStockId] = useState(query.get("stock") || ""),
    [product, setProduct] = useState(query.get("product") || "");
  const [quantity, setQuantity] = useState(query.get("quantity") || ""),
    [dateInput, setDate] = useState(today()),
    [days, setDays] = useState("30");
  const [warehouse, setWarehouse] = useState<Entity>(),
    [unit, setUnit] = useState<Entity>(),
    [unitId, setUnitId] = useState("");
  const [harvest, setHarvest] = useState(query.get("harvest") || ""),
    [supplier, setSupplier] = useState(""),
    [packaging, setPackaging] = useState(query.get("packaging") || ""),
    [condition, setCondition] = useState(""),
    [notes, setNotes] = useState("");
  const [saved, setSaved] = useState<Entity>(),
    [message, setMessage] = useState("");
  const list =
    stocks.data?.filter(
      (row) =>
        row.context === "OWNED" &&
        !row.row.unit_id &&
        Number(row.row.availableQuantityKg ?? row.quantity) > 0,
    ) || [];
  const stock =
    mode === "existing" ? list.find((item) => item.id === stockId) : undefined;
  const id = stock?.product || product,
    available = stock?.row.availableQuantityKg ?? stock?.quantity;
  const daysNumber = Number(days),
    expected = collection(dateInput, daysNumber);
  const selectedOptions = useApi<Entity[]>(
    endpoint +
      "/options" +
      params({
        productId: id,
        warehouseId: warehouse?.id,
        quantityKg: quantity,
        arrivalOn: dateInput,
        durationDays: daysNumber,
      }),
    step >= 2 && !!warehouse && !!expected && Number(quantity) > 0,
  );
  const eligible = selectedOptions.data?.filter((item) => item.canFit === true);
  const accepted = eligible?.find((item) => item.unitId === unitId);
  const selectedUnit = step >= 2 ? accepted : unit;
  const [errors,setErrors]=useState<Record<string,string>>({});
  function clear(key:string) {
    setErrors(current => {
      const next={...current};
      delete next[key];
      return next;
    });
    setMessage("");
    command.clearError();
  }
  function next() {
    const issues:Record<string,string>={};
    if (step===0) {
      if (!id || (mode==="existing" && !stock)) issues.bookingProduct="Choose an option to continue.";
      if (!/^\d+(?:\.\d{1,3})?$/.test(quantity) || Number(quantity)<=0 || Number(quantity)>1e9)
        issues.bookingQuantity="Enter a quantity greater than zero, with up to three decimal places.";
      else if (stock && Number(quantity)>Number(available)) issues.bookingQuantity="Check the remaining stock and enter a smaller quantity.";
    }
    if (step===1 && !warehouse) {
      setMessage(t("Select a warehouse to continue."));
      return;
    }
    if (step===2) {
      if (!dateInput) issues.bookingArrival="Choose the planned arrival date.";
      else if (dateInput<today()) issues.bookingArrival="Choose today or a later arrival date.";
      if (!Number.isInteger(daysNumber) || daysNumber<1 || daysNumber>3650) issues.bookingDuration="Choose a duration from 1 to 3650 days.";
      if (!selectedUnit && !issues.bookingArrival && !issues.bookingDuration) issues.bookingUnit="Choose a storage unit to continue.";
      if (mode==="new" || (mode==="existing" && user?.role==="FARMER" && !stock?.row.origin_on)) {
        if (user?.role==="FARMER" && (!harvest || harvest>today())) issues.bookingHarvest="Choose a date within the allowed range.";
        if (user?.role!=="FARMER" && !supplier.trim()) issues.bookingSupplier="Please complete this field.";
      }
    }
    setErrors(issues);
    const first=Object.keys(issues)[0];
    if(first){
      setMessage(t("Check the highlighted fields"));
      requestAnimationFrame(()=>focusField(document.getElementById(first)));
      return;
    }
    setMessage("");
    setStep(step+1);
  }
  async function submit() {
    if (!selectedUnit || !warehouse) return;
    const result = await command.run<Entity>(endpoint, {
      productId: id,
      warehouseId: warehouse.id,
      unitId: selectedUnit.unitId,
      storageType: selectedUnit.storageType,
      quantityKg: quantity,
      arrivalOn: dateInput,
      durationDays: daysNumber,
      sourceStockId: stock?.id,
      ownProduce: user?.role === "FARMER",
      harvestOn: harvest || undefined,
      supplierLotReference: supplier || undefined,
      packaging,
      declaredCondition: condition,
      notes,
    });
    if (result) setSaved(result);
  }
  const crop = products.find(id);
  const issue=feedback(command.error);
  const recovery = issue.code === "STOCK_COMMITTED" || issue.code === "INVALID_QUANTITY" ? 0
    : issue.code === "INSUFFICIENT_CAPACITY" || issue.code === "INCOMPATIBLE_STORAGE" ? 1
    : issue.code === "INVALID_BOOKING_DATE" || issue.code === "INVALID_DURATION" ? 2 : undefined;
  function recoverBooking(){
    if(recovery==null)return;
    command.clearError();
    setStep(recovery);
    const id=recovery===0?"bookingQuantity":recovery===2?(issue.code==="INVALID_DURATION"?"bookingDuration":"bookingArrival"):"bookingWarehouseSearch";
    requestAnimationFrame(()=>focusField(document.getElementById(id)));
  }
  return (
    <section className="wh-page v10-page">
      <PageHeading title="Book Warehouse Storage" description="" />
      {saved ? (
        <section className="card v10-stack" role="status">
          <h2>{t("Application submitted")}</h2>
          <p>
            {t("Receipt")} {receipt(saved.id)}
          </p>
          <Button asChild>
            <Link to={"/my-requests?record=" + saved.id}>
              {t("Track Application")}
            </Link>
          </Button>
        </section>
      ) : (
        <>
          <Steps
            labels={["Product", "Warehouse", "Booking Details", "Review"]}
            current={step}
          />
          {step === 0 && (
            <section className="card v10-stack">
              <div
                className="v7-chips"
                role="group"
                aria-label={t("Choose product source")}
              >
                <button
                  aria-pressed={mode === "new"}
                  onClick={() => setMode("new")}
                >
                  {t("New product")}
                </button>
                <button
                  aria-pressed={mode === "existing"}
                  onClick={() => setMode("existing")}
                >
                  {t("Existing personal stock")}
                </button>
              </div>
              {mode === "existing" && (
                <LoadState loading={stocks.isLoading} error={stocks.error} />
              )}
              {mode === "existing" ? (
                <label className="field">
                  {t("Existing personal stock")}
                  <select
                    id="bookingProduct" aria-label={t("Existing personal stock")} aria-invalid={!!errors.bookingProduct} aria-describedby={errors.bookingProduct ? "bookingProduct-feedback" : undefined}
                    value={stockId}
                    onChange={(e) => {
                      setStockId(e.target.value);clear("bookingProduct");
                      setWarehouse(undefined);
                    }}
                  >
                    <option value="">{t("Choose a record")}</option>
                    {list.map((item) => (
                      <option key={item.id} value={item.id}>
                        {products.name(item.product) || item.name} ·{" "}
                        {amount(
                          item.row.availableQuantityKg ?? item.quantity,
                          "kg",
                        )}{" "}
                        · {item.place}
                      </option>
                    ))}
                  </select>
                </label>
              ) : (
                <label className="field">
                  {t("Product")}
                  <select
                    id="bookingProduct" aria-invalid={!!errors.bookingProduct} aria-describedby={errors.bookingProduct ? "bookingProduct-feedback" : undefined} value={product}
                    onChange={(e) => {
                      setProduct(e.target.value);clear("bookingProduct");
                      setWarehouse(undefined);
                    }}
                  >
                    <option value="">{t("Choose a record")}</option>
                    {products.items.map((row) => (
                      <option key={row.id} value={row.id}>
                        {products.name(row.id)}
                      </option>
                    ))}
                  </select>
                </label>
              )}
              {errors.bookingProduct && <small id="bookingProduct-feedback" className="inline-validation">{t(errors.bookingProduct)}</small>}
              <Field id="bookingQuantity" min="0.001" required placeholder="For example, 25" error={errors.bookingQuantity}
                label="Requested quantity (kg)"
                value={quantity}
                onChange={(value) => {
                  setQuantity(value);clear("bookingQuantity");
                  setWarehouse(undefined);
                }}
                type="number"
              />
              {stock && (
                <p>
                  {t("Available to transfer")}: {amount(available, "kg")}
                </p>
              )}
            </section>
          )}
          {step === 1 && (
            <FacilityChoices
              product={id}
              quantity={quantity}
              arrival={dateInput}
              days={daysNumber}
              selected={warehouse}
              onPick={(w, u) => {
                setWarehouse(w);
                setUnit(u);
                setUnitId(text(u.unitId));
                setStep(2);
                setMessage("");
              }}
            />
          )}
          {step === 2 && (
            <section className="card v10-stack">
              <h2>{text(warehouse?.name)}</h2>
              <Field id="bookingArrival" label="Planned arrival" type="date" min={today()} required value={dateInput} error={errors.bookingArrival}
                onChange={value=>{setDate(value);clear("bookingArrival");}}/>
              <div
                className="v7-chips"
                role="group"
                aria-label={t("Storage duration")}
              >
                {extraDays.map((n) => (
                  <button
                    key={n}
                    aria-pressed={days === String(n)}
                    onClick={() => {setDays(String(n));clear("bookingDuration");}}
                  >
                    {new Intl.NumberFormat(
                      language === "bn" ? "bn-BD" : "en-BD",
                    ).format(n)}{" "}
                    {t("days")}
                  </button>
                ))}
              </div>
              <Field id="bookingDuration" min="1" max="3650" step="1" required error={errors.bookingDuration}
                label="Storage duration"
                value={days}
                type="number"
                onChange={value=>{setDays(value);clear("bookingDuration");}}
              />
              <p>
                {t("Expected collection")}: <strong>{date(expected)}</strong>
              </p>
              <label className="field">
                {t("Storage type")}
                <select
                  id="bookingUnit" aria-invalid={!!errors.bookingUnit} aria-describedby={errors.bookingUnit ? "bookingUnit-feedback" : undefined} aria-label={t("Storage type")}
                  value={selectedUnit ? unitId : ""}
                  onChange={(e) => {setUnitId(e.target.value);clear("bookingUnit");}}
                >
                  <option value="">{t("Choose a storage unit")}</option>
                  {eligible?.map((item) => (
                    <option key={text(item.unitId)} value={text(item.unitId)}>
                      {text(item.unitName) || t(text(item.storageType))}
                    </option>
                  ))}
                </select>
              </label>
              {errors.bookingUnit && <small id="bookingUnit-feedback" className="inline-validation">{t(errors.bookingUnit)}</small>}
              {selectedUnit && (
                <small>
                  {t(text(selectedUnit.storageType))} ·{" "}
                  {amount(selectedUnit.availableKg, "kg")} {t("available")}
                </small>
              )}
              <LoadState
                loading={selectedOptions.isLoading}
                error={selectedOptions.error}
              />
              {(mode === "new" ||
                (mode === "existing" &&
                  user?.role === "FARMER" &&
                  !stock?.row.origin_on)) &&
                (user?.role === "FARMER" ? (
                  <Field
                    id="bookingHarvest" max={today()} required error={errors.bookingHarvest} label="Harvest date"
                    type="date"
                    value={harvest}
                    onChange={value=>{setHarvest(value);clear("bookingHarvest");}}
                  />
                ) : (
                  <Field
                    id="bookingSupplier" required error={errors.bookingSupplier} label="Supplier or lot reference"
                    value={supplier}
                    onChange={value=>{setSupplier(value);clear("bookingSupplier");}}
                  />
                ))}
              <Advanced title="Packaging and instructions">
                <div className="v10-stack">
                  <Field
                    label="Packaging method"
                    value={packaging}
                    onChange={setPackaging}
                  />
                  <label className="field">
                    {t("Product Condition")}
                    <select
                      value={condition}
                      onChange={(e) => setCondition(e.target.value)}
                    >
                      <option value="">{t("Unknown")}</option>
                      {["GOOD", "AT_RISK", "SPOILED"].map((state) => (
                        <option key={state} value={state}>
                          {t(state)}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="field">
                    {t("Additional instructions")}
                    <textarea
                      maxLength={1000}
                      value={notes}
                      onChange={(e) => setNotes(e.target.value)}
                    />
                  </label>
                </div>
              </Advanced>
            </section>
          )}
          {step === 3 && (
            <>
              <section className="card v10-hero">
                <ProductImage product={crop} productId={id} />
                <div>
                  <h2>{products.name(id) || stock?.name || t("Product")}</h2>
                  <strong>{amount(quantity, "kg")}</strong>
                  <p>
                    {text(warehouse?.name)} ·{" "}
                    {t(text(selectedUnit?.storageType))}
                  </p>
                </div>
              </section>
              <BookingDates
                terms={{
                  arrivalOn: dateInput,
                  collectionOn: expected,
                  durationDays: daysNumber,
                  storageType: selectedUnit?.storageType,
                }}
              />
              <Estimate quote={selectedUnit} />
            </>
          )}
          <ErrorPanel error={command.error}
            retry={issue.retryable && !command.pending ? ()=>void submit() : undefined}
            actions={recovery!=null && <Button type="button" variant="secondary" onClick={recoverBooking}>{t(recovery===1?"Choose another warehouse":"Correct booking details")}</Button>}/>
          {message && (
            <p className="notice" role="alert">
              {message}
            </p>
          )}
          <div className="actions v10-actions">
            {step > 0 && (
              <Button
                variant="secondary"
                onClick={() => {
                  setStep(step - 1);
                  setMessage("");
                }}
              >
                {t("Back")}
              </Button>
            )}
            {step < 3 ? (
              <Button
                onClick={next}
                disabled={
                  (step === 0 && mode === "existing" && stocks.isLoading) ||
                  (step === 1 && !warehouse) ||
                  (step === 2 && selectedOptions.isLoading)
                }
              >
                {t("Continue")}
              </Button>
            ) : (
              <Button
                onClick={() => void submit()}
                disabled={command.pending || !selectedUnit}
              >
                {t("Submit Application")}
              </Button>
            )}
          </div>
        </>
      )}
    </section>
  );
}

function BookingDates({
  terms,
  collectionOn,
}: {
  terms: Entity;
  collectionOn?: unknown;
}) {
  const { t, language } = useLocale();
  return (
    <dl className="wh-metrics v10-dates">
      <div>
        <dt>{t("Planned arrival")}</dt>
        <dd>{date(terms.arrivalOn)}</dd>
      </div>
      <div>
        <dt>{t("Expected collection")}</dt>
        <dd>{date(collectionOn ?? terms.collectionOn)}</dd>
      </div>
      <div>
        <dt>{t("Storage duration")}</dt>
        <dd>
          {terms.durationDays == null
            ? t("Unavailable")
            : new Intl.NumberFormat(
                language === "bn" ? "bn-BD" : "en-BD",
              ).format(Number(terms.durationDays)) +
              " " +
              t("days")}
        </dd>
      </div>
    </dl>
  );
}
const nextSteps: Record<string, string> = {
  SUBMITTED: "Waiting for warehouse review.",
  PROPOSED: "Review the warehouse proposal.",
  CONSENTED: "Bring your product on the agreed date.",
  ARRIVED: "The warehouse is checking your product.",
  STORED: "Your product has been deposited.",
};
const phaseLabels: Record<string, string> = {
  SUBMITTED: "Application Submitted",
  PROPOSED: "Proposal Ready",
  CONSENTED: "Awaiting Arrival",
  ARRIVED: "Physical Inspection",
  STORED: "Active Storage",
};
function bookingStatus(request: Entity, plan?: Entity) {
  if (
    plan?.phase === "STORED" &&
    plan.remainingQuantityKg != null &&
    Number(plan.remainingQuantityKg) === 0
  )
    return "Collection completed";
  return request.status === "APPROVED"
    ? "Final Approval"
    : request.status === "CANCELLED" || request.status === "REJECTED"
      ? text(request.status)
      : phaseLabels[text(plan?.phase)];
}
function BookingCard({ row }: { row: Entity }) {
  const products = useProductNames(),
    plan = useApi<Entity>(bookingPath(row.id)),
    { t } = useLocale(),
    terms = asEntity(plan.data?.terms);
  const state = bookingStatus(row, plan.data);
  return (
    <CropRow
      row={row}
      product={products.find(productId(row))}
      detail={"/my-requests?record=" + row.id}
      status={state}
    >
      <span>
        <FriendlyReference kind="warehouse" value={warehouseId(row)} />
      </span>
      {terms.arrivalOn != null && (
        <small>
          {date(terms.arrivalOn)} →{" "}
          {date(plan.data?.collectionOn ?? terms.collectionOn)}
        </small>
      )}
      <span>
        {t("Estimated total")}:{" "}
        {amount(asEntity(plan.data?.quote).estimatedTotalBdt)}
      </span>
    </CropRow>
  );
}
export function Applications({ compact = false }: { compact?: boolean }) {
  const [query, setQuery] = useSearchParams(),
    selected = query.get("record"),
    { t } = useLocale();
  const requests = useWarehouseRows("/storage-requests", {});
  if (selected && !compact)
    return <ApplicationDetail id={selected} close={() => setQuery({})} />;
  const list = compact
    ? requests.data?.filter(activeApplication)
    : requests.data;
  return (
    <section className="wh-page">
      {!compact && (
        <PageHeading
          title="My Storage Applications"
          description=""
          action={
            <Button asChild>
              <Link to="/store">{t("Book Warehouse Storage")}</Link>
            </Button>
          }
        />
      )}
      <LoadState loading={requests.isLoading} error={requests.error} />
      <div className="wh-list">
        {list?.map((row) => (
          <BookingCard key={row.id} row={row} />
        ))}
      </div>
      {list?.length === 0 && (
        <EmptyWarehouse
          message="No storage applications yet"
          action="Book Warehouse Storage"
          to="/store"
        />
      )}
    </section>
  );
}
function ApplicationDetail({ id, close }: { id: string; close: () => void }) {
  const { t } = useLocale(),
    products = useProductNames(),
    record = useApi<Entity>("/storage-requests/" + id),
    plan = useApi<Entity>(bookingPath(id));
  const row = record.data,
    booking = plan.data,
    history = useApi<Entity[]>("/storage-requests/" + id + "/history", !!row);
  const phase = text(booking?.phase);
  return (
    <section className="wh-page">
      <Button variant="ghost" onClick={close}>
        {t("Back to Applications")}
      </Button>
      <PageHeading title="Storage Application" description="" />
      <LoadState
        loading={record.isLoading || plan.isLoading}
        error={record.error || plan.error}
      />
      {row && (
        <>
          <CropRow
            row={row}
            product={products.find(productId(row))}
            status={bookingStatus(row, booking)}
          >
            <FriendlyReference kind="warehouse" value={warehouseId(row)} />
          </CropRow>
          {booking?.phase && <BookingFacts booking={booking} />}
          {activeApplication(row) && nextSteps[phase] && (
            <p>{t(nextSteps[phase])}</p>
          )}
          {row.status === "SUBMITTED" && phase === "PROPOSED" && (
            <div className="actions">
              <ActionForm
                title="Accept Proposal"
                path={bookingPath(id) + "/accept"}
                omitBody
                compactReceipt
              />
              <ActionForm
                title="Decline Proposal"
                path={bookingPath(id) + "/decline"}
                omitBody
                compactReceipt
              />
            </div>
          )}
          {activeApplication(row) && (
            <ActionForm
              title="Cancel Application"
              path={"/storage-requests/" + id + "/cancel"}
              fields={[field("reason")]}
              compactReceipt
            />
          )}
          {phase === "STORED" && <ReleaseHistory booking={booking!} />}
          {phase === "STORED" && Number(booking?.remainingQuantityKg) > 0 && (
            <Extensions booking={booking!} />
          )}
          <Advanced title="Application timeline">
            {history.data?.map((event, i) => (
              <p key={i}>
                {date(event.occurredAt ?? event.occurred_at)} ·{" "}
                {t(text(event.toStatus ?? event.to_status))}
              </p>
            ))}
            <BookingEvents booking={booking} />
          </Advanced>
        </>
      )}
    </section>
  );
}
export function BookingFacts({ booking }: { booking: Entity }) {
  const { t } = useLocale(),
    terms = asEntity(booking.terms),
    proposal = asEntity(booking.proposal);
  return (
    <>
      <section className="card v10-stack">
        <h2>{t("Booking Details")}</h2>
        <BookingDates terms={terms} collectionOn={booking.collectionOn} />
        <p>
          {amount(terms.quantityKg, "kg")} · {t(text(terms.storageType))}
        </p>
        {!!booking.packaging && (
          <p>
            {t("Packaging method")}: {text(booking.packaging)}
          </p>
        )}
        {!!booking.declaredCondition && (
          <p>
            {t("Product Condition")}: {t(text(booking.declaredCondition))}
          </p>
        )}
        {!!booking.storedOn && (
          <p>
            {t("Stored on")}: {date(booking.storedOn)}
          </p>
        )}
      </section>
      <Estimate quote={asEntity(booking.quote)} />
      {booking.actualRateId != null &&
        asEntity(booking.quote).rateId != null &&
        booking.actualRateId !== asEntity(booking.quote).rateId && (
          <p className="notice">
            {t(
              "The booking quote is saved. The applicable rate at deposit determines actual charges.",
            )}
          </p>
        )}
      {booking.phase === "PROPOSED" && proposal.terms != null && (
        <section className="card v10-stack">
          <h2>{t("Warehouse proposal")}</h2>
          <BookingDates terms={asEntity(proposal.terms)} />
          <p>
            {amount(asEntity(proposal.terms).quantityKg, "kg")} ·{" "}
            {t(text(asEntity(proposal.terms).storageType))} ·{" "}
            {amount(asEntity(proposal.quote).estimatedTotalBdt)}
          </p>
        </section>
      )}
    </>
  );
}
function BookingEvents({ booking }: { booking?: Entity }) {
  const { t } = useLocale();
  return (
    <>
      {(Array.isArray(booking?.history)
        ? (booking.history as Entity[])
        : []
      ).map((event, i) => (
        <p key={i}>
          {date(event.occurredAt)} · {t(text(event.event))}{" "}
          {asEntity(event.details).packagingCondition != null &&
            "· " + t(text(asEntity(event.details).packagingCondition))}
        </p>
      ))}
    </>
  );
}
export function BookingReview({
  booking,
  row,
  manager,
}: {
  booking: Entity;
  row: Entity;
  manager: boolean;
}) {
  const terms = asEntity(booking.terms),
    phase = text(booking.phase),
    id = text(row.id),
    { t } = useLocale();
  const options = useApi<Entity[]>(
    endpoint +
      "/options" +
      params({
        productId: productId(row),
        warehouseId: warehouseId(row),
        quantityKg: terms.quantityKg,
        arrivalOn: terms.arrivalOn,
        durationDays: terms.durationDays,
      }),
    activeApplication(row) && !!terms.arrivalOn,
  );
  const matching = options.data?.filter(
    (item) => item.storageType === terms.storageType,
  );
  return (
    <>
      <BookingFacts booking={booking} />
      {!!matching && (
        <section className="card v10-stack">
          <h2>{t("Current compatibility and space")}</h2>
          {matching.length ? (
            matching.map((unit) => (
              <p key={text(unit.unitId)}>
                {text(unit.unitName)} · {amount(unit.availableKg, "kg")} ·{" "}
                {t(
                  unit.canFit === true
                    ? "Quantity fits"
                    : "Insufficient capacity",
                )}
              </p>
            ))
          ) : (
            <p>{t("No compatible unit can fit this quantity")}</p>
          )}
        </section>
      )}
      {row.status === "SUBMITTED" && (
        <div className="actions">
          {manager && phase === "SUBMITTED" && (
            <ActionForm
              title="Give Preliminary Consent"
              path={bookingPath(id) + "/consent"}
              omitBody
              compactReceipt
            />
          )}
          {manager &&
            ["SUBMITTED", "PROPOSED", "CONSENTED"].includes(phase) && (
              <ActionForm
                title="Propose Changes"
                path={bookingPath(id) + "/propose"}
                compactReceipt
                initial={Object.fromEntries(
                  bookingFields.map((key) => [key, terms[key]]),
                )}
                fields={[
                  field("arrivalOn", { type: "date" }),
                  field("durationDays", { type: "integer", min: 1, max: 3650 }),
                  decimal("quantityKg"),
                  select("storageType", types),
                ]}
              />
            )}
          {phase === "CONSENTED" && (
            <ActionForm
              title="Record Arrival"
              path={bookingPath(id) + "/arrive"}
              omitBody
              compactReceipt
            />
          )}
        </div>
      )}
      {row.status === "APPROVED" && (
        <AllocationAction
          id={id}
          current={booking.allocatedUnitId}
          warehouse={warehouseId(row)}
        />
      )}
      {phase === "STORED" && (
        <Extensions booking={booking} manager={manager} staff={!manager} />
      )}
      <Advanced title="Booking history">
        <BookingEvents booking={booking} />
      </Advanced>
    </>
  );
}
function AllocationAction({
  id,
  current,
  warehouse,
}: {
  id: string;
  current: unknown;
  warehouse: string;
}) {
  const { t } = useLocale();
  const allocation = useApi<Entity>("/storage-requests/" + id + "/allocations");
  const options = (
    Array.isArray(allocation.data?.items)
      ? (allocation.data.items as Entity[])
      : []
  ).filter((row) => row.eligible === true);
  const ids = options.map((row) => text(row.unitId));
  const units = useApi<Page<Entity>>(
    "/warehouses/" + warehouse + "/storage-units?size=100",
    !!warehouse,
  );
  const labels = Object.fromEntries(
    ids.map((unit) => [
      unit,
      text(
        rows(units.data).find((row) => row.id === unit)?.code ||
          t("Storage unit"),
      ),
    ]),
  );
  return (
    <section className="card v10-stack">
      <h2>{t("Storage allocation")}</h2>
      <LoadState loading={allocation.isLoading} error={allocation.error} />
      {current != null && (
        <p>
          <FriendlyReference kind="unit" value={current} />
        </p>
      )}
      {ids.length > 0 && (
        <ActionForm
          title={current ? "Change storage unit" : "Select storage unit"}
          path={bookingPath(id) + "/allocate"}
          compactReceipt
          fields={[
            select("unitId", ids, {
              optionLabels: labels,
              initial: current ?? allocation.data?.suggestedUnitId,
            }),
          ]}
        />
      )}
    </section>
  );
}
function ReleaseHistory({ booking }: { booking: Entity }) {
  const { t } = useLocale();
  const releases = useWarehouseRows(
    "/releases",
    { batchId: booking.batchId },
    !!booking.batchId,
  );
  if (!releases.data?.length) return null;
  return (
    <Advanced title="Release history">
      {releases.data.map((row) => (
        <p key={row.id}>
          {date(row.releasedAt ?? row.released_at)} ·{" "}
          {amount(row.quantityKg, "kg")}
        </p>
      ))}
      <Link to="/releases">{t("View Details")}</Link>
    </Advanced>
  );
}
function Extensions({
  booking,
  manager = false,
  staff = false,
}: {
  booking: Entity;
  manager?: boolean;
  staff?: boolean;
}) {
  const { t } = useLocale(),
    extension = asEntity(booking.extension),
    id = text(booking.id);
  const pending =
    extension.status === "REQUESTED" || extension.status === "PROPOSED";
  return (
    <section className="card v10-stack">
      <h2>{t("Storage Extension")}</h2>
      {extension.status != null && (
        <p>
          <Status value={extension.status} /> · {date(extension.collectionOn)} ·{" "}
          {amount(asEntity(extension.quote).estimatedTotalBdt)}
        </p>
      )}
      <div className="actions">
        {!manager && !staff && !pending && (
          <ActionForm
            title="Request Extension"
            path={bookingPath(id) + "/extend"}
            fields={[
              field("additionalDays", { type: "integer", min: 1, max: 3650 }),
            ]}
            compactReceipt
          />
        )}
        {manager && extension.status === "REQUESTED" && (
          <>
            <ActionForm
              title="Approve Extension"
              path={bookingPath(id) + "/approve-extension"}
              omitBody
              compactReceipt
            />
            <ActionForm
              title="Reject Extension"
              path={bookingPath(id) + "/reject-extension"}
              fields={[field("reason")]}
              compactReceipt
            />
            <ActionForm
              title="Revise Extension"
              path={bookingPath(id) + "/revise-extension"}
              fields={[
                field("additionalDays", { type: "integer", min: 1, max: 3650 }),
              ]}
              compactReceipt
            />
          </>
        )}
        {!manager && !staff && extension.status === "PROPOSED" && (
          <>
            <ActionForm
              title="Accept Extension"
              path={bookingPath(id) + "/accept-extension"}
              omitBody
              compactReceipt
            />
            <ActionForm
              title="Decline Extension"
              path={bookingPath(id) + "/decline-extension"}
              omitBody
              compactReceipt
            />
          </>
        )}
      </div>
    </section>
  );
}
