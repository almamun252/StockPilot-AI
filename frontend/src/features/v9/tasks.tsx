import { useState } from "react";
import { Link, Navigate, useParams } from "react-router-dom";
import { ClipboardList, PackageCheck, Truck, ShieldCheck } from "lucide-react";
import { PageHeading } from "@/components/common";
import { Button } from "@/components/ui/button";
import {
  ActionForm,
  decimal,
  field,
  select,
  Reference,
} from "@/components/forms";
import { FriendlyReference, receipt } from "@/components/lookup";
import { Advanced, Steps } from "@/features/workspace/shared";
import { DepositAllocation } from "@/features/inventory/pages";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { asEntity, bookingPath, BookingReview } from "@/features/v10/booking";
import { useSession } from "@/features/auth/session";
import { native } from "@/features/v4/shared";
import { api, params } from "@/api/client";
import { useQueries } from "@tanstack/react-query";
import { amount, date } from "@/utils/format";
import type { Entity } from "@/types/api";
import {
  batchId,
  Capacity,
  CropRow,
  EmptyWarehouse,
  includes,
  LoadState,
  Metrics,
  ownerId,
  productId,
  quantity,
  remaining,
  routeFor,
  Status,
  text,
  usePeopleSearch,
  useProductNames,
  useWarehouse,
  useWarehouseRows,
  warehouseId,
  WarehouseSelector,
  when,
  type TaskKind,
} from "./shared";

const taskKinds = Object.keys(routeFor) as TaskKind[];
const icons = {
  new: ClipboardList,
  receive: PackageCheck,
  release: Truck,
  quality: ShieldCheck,
};
const intakeFinished = ["DEPOSITED", "CANCELLED", "REJECTED"];
const releaseFinished = ["EXECUTED", "CANCELLED", "REJECTED"];
const recordedReceipt = (row?: Entity) =>
  (row?.accepted === true || Number(row?.accepted) === 1) &&
  ["RECEIPT", "RECEIVING"].includes(text(row?.stage));
const conditionOptions = ["GOOD", "AT_RISK", "SPOILED"];
export function useTaskQueues(scope: ReturnType<typeof useWarehouse>) {
  const available = !!scope.id;
  const requests = useWarehouseRows(
    "/storage-requests",
    { warehouseId: scope.id },
    available,
  );
  const releases = useWarehouseRows(
    "/withdrawals",
    { warehouseId: scope.id },
    available,
  );
  const stock = useWarehouseRows(
    "/batches",
    { warehouseId: scope.id, status: "ACTIVE" },
    available,
  );
  const business = useApi<Entity>(
    "/v3/warehouses/" + scope.id + "/business",
    scope.owner,
  );
  const submitted = requests.data?.filter((r) => r.status === "SUBMITTED");
  const receiving = requests.data?.filter((r) => r.status === "APPROVED");
  const waitingRelease = releases.data?.filter(
    (r) =>
      r.status === "APPROVED" || (scope.manager && r.status === "SUBMITTED"),
  );
  return {
    requests,
    releases,
    stock,
    business,
    submitted,
    receiving,
    waitingRelease,
    error: requests.error || releases.error || stock.error,
    loading: requests.isLoading || releases.isLoading || stock.isLoading,
    counts: {
      new: submitted?.length,
      receive: receiving?.length,
      release: waitingRelease?.length,
      quality:
        business.data?.recordedConditionConcerns == null
          ? undefined
          : Number(business.data.recordedConditionConcerns),
    },
  };
}
export function WarehouseQuickActions({ id }: { id: string }) {
  const { t } = useLocale();
  return (
    <nav className="v7-quick-actions wh-quick" aria-label={t("Quick actions")}>
      {taskKinds.map((kind, i) => {
        const Icon = icons[kind];
        return (
          <Link
            key={kind}
            to={"/warehouse/tasks" + params({ queue: kind, warehouseId: id })}
          >
            <span className={"quick-icon tone-" + [0, 2, 1, 3][i]}>
              <Icon size={22} />
            </span>
            <strong>{t(routeFor[kind])}</strong>
          </Link>
        );
      })}
    </nav>
  );
}
export function WarehouseHome() {
  const scope = useWarehouse(),
    tasks = useTaskQueues(scope),
    { user } = useSession(),
    { t, language } = useLocale();
  const capacity = useApi<Entity>("/warehouses/" + scope.id, !!scope.id);
  const finance = useApi<Entity>(
    "/financial-summary" + params({ warehouseId: scope.id }),
    scope.manager && !!scope.id,
  );
  const financeData = finance.data;
  return (
    <section className="wh-page">
      <header className="wh-greeting">
        <h1>
          {t("Welcome back")}, {user?.displayName}
        </h1>
      </header>
      {!!scope.owned.length && (
        <nav className="wh-switch" aria-label={t("Business workspace")}>
          <Link aria-current="page" to="/">
            {t("Warehouse Business")}
          </Link>
          <Link to="/my-business">{t("My Product Business")}</Link>
        </nav>
      )}
      <WarehouseSelector scope={scope} />
      <LoadState
        loading={scope.workspace.isLoading || capacity.isLoading}
        error={scope.workspace.error || capacity.error || finance.error}
      />
      {!scope.id && !scope.workspace.isLoading && (
        <EmptyWarehouse message="No warehouse is assigned to your account" />
      )}
      {scope.id && (
        <section className="wh-summary">
          <h2>{t("Warehouse overview")}</h2>
          <Capacity row={capacity.data} />
          {scope.manager && (
            <Metrics
              values={[
                ["Received Payments", financeData?.collectedBdt, "money"],
                ["Outstanding Payments", financeData?.outstandingBdt, "money"],
              ]}
            />
          )}
        </section>
      )}
      <WarehouseQuickActions id={scope.id} />
      <section>
        <div className="wh-heading">
          <h2>{t("Today's Tasks")}</h2>
          <Link to="/warehouse/tasks">{t("View All")}</Link>
        </div>
        <LoadState loading={tasks.loading} error={tasks.error} />
        <div className="wh-task-summary">
          {taskKinds
            .filter((kind) => Number(tasks.counts[kind]) > 0)
            .map((kind) => (
              <Link
                key={kind}
                to={
                  "/warehouse/tasks" +
                  params({ queue: kind, warehouseId: scope.id })
                }
              >
                <span>{t(routeFor[kind])}</span>
                <strong>
                  {new Intl.NumberFormat(
                    language === "bn" ? "bn-BD" : "en-BD",
                  ).format(tasks.counts[kind]!)}
                </strong>
              </Link>
            ))}
        </div>
        {!tasks.loading &&
          !tasks.error &&
          !taskKinds.some((k) => Number(tasks.counts[k]) > 0) && (
            <EmptyWarehouse message="No pending warehouse tasks" />
          )}
      </section>
    </section>
  );
}
const statusChoices = ["Pending", "In Progress", "Completed"] as const;
function matchingStatus(
  row: Entity,
  kind: TaskKind,
  view: string,
  manager: boolean,
) {
  const state = text(row.status);
  if (kind === "new" || kind === "receive") {
    if (view === "Completed")
      return kind === "receive"
        ? state === "DEPOSITED"
        : state === "APPROVED" || intakeFinished.includes(state);
    return kind === "new" ? state === "SUBMITTED" : state === "APPROVED";
  }
  if (view === "Completed") return releaseFinished.includes(state);
  if (view === "In Progress") return manager && state === "APPROVED";
  return manager ? state === "SUBMITTED" : state === "APPROVED";
}
export function TaskCenter({ initial = "new" }: { initial?: TaskKind }) {
  const scope = useWarehouse(),
    tasks = useTaskQueues(scope),
    products = useProductNames(),
    { t, language } = useLocale();
  const legacyStatus = scope.query.get("status");
  const proposed =
    scope.query.get("queue") ||
    (initial === "new" && legacyStatus === "APPROVED" ? "receive" : initial);
  const kind = (
    taskKinds.includes(proposed as TaskKind) ? proposed : initial
  ) as TaskKind;
  const [view, setView] = useState<string>(
      initial === "release" && legacyStatus === "APPROVED"
        ? "In Progress"
        : "Pending",
    ),
    [search, setSearch] = useState("");
  const people = usePeopleSearch(search);
  const number = new Intl.NumberFormat(language === "bn" ? "bn-BD" : "en-BD");
  const batches = new Map(tasks.stock.data?.map((row) => [row.id, row]));
  const list =
    kind === "quality"
      ? tasks.stock.data || []
      : kind === "release"
        ? tasks.releases.data || []
        : tasks.requests.data || [];
  const candidates = list.filter(
    (row) =>
      kind === "quality" || matchingStatus(row, kind, view, scope.manager),
  );
  const needsEvidence =
    kind === "quality" ||
    (view !== "Completed" && (kind === "new" || kind === "receive"));
  const evidence = useQueries({
    queries: needsEvidence
      ? candidates.map((row) => {
          const path =
            kind === "quality"
              ? "/batches/" + row.id + "/quality-inspections"
              : "/storage-requests/" + row.id + "/inspections";
          return {
            queryKey: ["api", path],
            queryFn: ({ signal }: { signal: AbortSignal }) =>
              api<Entity[]>(path, { signal }),
            retry: false,
            staleTime: 30000,
          };
        })
      : [],
  });
  const evidenceLoading = evidence.some((item) => item.isLoading);
  const normalized = candidates
    .filter((row, index) => {
      if (!needsEvidence) return true;
      const observations = evidence[index]?.data;
      if (!observations) return false;
      const latest =
        kind === "quality" || native ? observations[0] : observations.at(-1);
      if (kind === "quality") {
        if (view === "Pending") return !latest;
        return view === "In Progress"
          ? !!latest && latest.condition !== "GOOD"
          : latest?.condition === "GOOD";
      }
      const started = kind === "receive" ? recordedReceipt(latest) : !!latest;
      return view === "Pending" ? !started : started;
    })
    .map((row) =>
      kind === "release"
        ? {
            ...row,
            productId:
              productId(row) || productId(batches.get(batchId(row)) || {}),
          }
        : row,
    );
  const batchFilter = scope.query.get("batch");
  const found = normalized.filter(
    (row) =>
      (kind !== "release" || !batchFilter || batchId(row) === batchFilter) &&
      (!search ||
        products.search(search, productId(row)) ||
        people.has(ownerId(row))),
  );
  const directRecord = scope.query.get("record");
  if (initial === "quality" && batchFilter)
    return (
      <Navigate
        to={"/warehouse/quality/" + encodeURIComponent(batchFilter)}
        replace
      />
    );
  if (directRecord && initial !== "quality")
    return (
      <Navigate
        to={
          "/warehouse/" +
          (initial === "release" ? "withdrawals/" : "requests/") +
          encodeURIComponent(directRecord)
        }
        replace
      />
    );
  return (
    <section className="wh-page">
      <PageHeading title="Warehouse Tasks" description="" />
      <WarehouseSelector scope={scope} />
      <div
        className="v7-chips wh-task-tabs"
        role="group"
        aria-label={t("Task category")}
      >
        {taskKinds.map((k) => (
          <button
            key={k}
            aria-pressed={k === kind}
            onClick={() => {
              scope.setQuery((old) => {
                const next = new URLSearchParams(old);
                next.set("queue", k);
                return next;
              });
              setView("Pending");
            }}
          >
            {t(routeFor[k])}
            {tasks.counts[k] != null && (
              <b>{number.format(tasks.counts[k]!)}</b>
            )}
          </button>
        ))}
      </div>
      <div className="v7-chips" role="group" aria-label={t("Status")}>
        {statusChoices.map((s) => (
          <button key={s} aria-pressed={s === view} onClick={() => setView(s)}>
            {t(s)}
          </button>
        ))}
      </div>
      <input
        className="wh-search"
        type="search"
        aria-label={t("Search product or customer")}
        placeholder={t("Search product or customer")}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      <LoadState
        loading={tasks.loading || scope.workspace.isLoading || evidenceLoading}
        error={
          tasks.error ||
          scope.workspace.error ||
          evidence.find((item) => item.error)?.error
        }
      />
      <div className="wh-list">
        {found.map((row) => (
          <TaskRow
            row={row}
            key={row.id}
            kind={kind}
            product={products.find(productId(row))}
          />
        ))}
      </div>
      {!tasks.loading &&
        !scope.workspace.isLoading &&
        !evidenceLoading &&
        !found.length && (
          <EmptyWarehouse
            message={search ? "No matching records" : "No tasks in this view"}
          />
        )}
    </section>
  );
}
function TaskRow({
  row,
  kind,
  product,
}: {
  row: Entity;
  kind: TaskKind;
  product?: Entity;
}) {
  const { t } = useLocale();
  const batch = useApi<Entity>(
    "/batches/" + batchId(row),
    kind === "release" && !productId(row) && !!batchId(row),
  );
  const item =
    kind === "release"
      ? { ...row, productId: productId(row) || productId(batch.data || {}) }
      : row;
  const path =
    kind === "release"
      ? "/warehouse/withdrawals/"
      : kind === "quality"
        ? "/warehouse/quality/"
        : "/warehouse/requests/";
  const action =
    kind === "quality"
      ? "Inspect Quality"
      : kind === "receive" && row.status === "APPROVED"
        ? "Receive Products"
        : kind === "release" && row.status === "APPROVED"
          ? "Release Products"
          : "View Details";
  return (
    <CropRow row={item} product={product} detail={path + row.id}>
      <Link to={path + row.id}>{t(action)}</Link>
    </CropRow>
  );
}
export function WarehouseRequestDetail() {
  const { id } = useParams(),
    { t } = useLocale(),
    { user } = useSession(),
    products = useProductNames();
  const request = useApi<Entity>("/storage-requests/" + id, !!id);
  const row = request.data;
  const booking = useApi<Entity>(bookingPath(id),!!row);
  const isBooked = !!booking.data?.phase;
  const inspections = useApi<Entity[]>(
    "/storage-requests/" + id + "/inspections",
    !!row,
  );
  const capacity = useApi<Entity>(
    "/warehouses/" + warehouseId(row || {}),
    !!row && !!warehouseId(row || {}),
  );
  const history = useApi<Entity[]>(
    "/storage-requests/" + id + "/history",
    !!row,
  );
  const inspecting = (row?.status === "SUBMITTED" || row?.status === "APPROVED") && !booking.isLoading && (!isBooked || (booking.data?.phase === "ARRIVED" && (row?.status!=="APPROVED" || !!booking.data.allocatedUnitId)));
  const check = native ? inspections.data?.[0] : inspections.data?.at(-1);
  const accepted = check?.accepted === true || Number(check?.accepted) === 1;
  const received = recordedReceipt(check);
  const stage =
    row?.status === "DEPOSITED"
      ? 6
      : row?.status === "APPROVED"
        ? received
          ? 5
          : 3
        : row?.status === "REJECTED"
          ? 2
          : check
            ? 2
            : 1;
  return (
    <section className="wh-page">
      <Link className="wh-back" to="/warehouse/tasks">
        ← {t("Warehouse Tasks")}
      </Link>
      <PageHeading title="Storage Request" description="" />
      <LoadState
        loading={request.isLoading || inspections.isLoading || booking.isLoading}
        error={request.error || inspections.error || capacity.error || booking.error}
      />
      {row && (
        <>
          <CropRow row={row} product={products.find(productId(row))} />
          {row.status !== "CANCELLED" && (
            <Steps
              labels={[
                "Request",
                "Inspection",
                "Decision",
                "Allocation",
                "Receiving",
                "Deposit",
              ]}
              current={stage}
            />
          )}
          <div className="card wh-context">
            <p>
              <FriendlyReference value={warehouseId(row)} kind="warehouse" /> ·{" "}
              {date(when(row))}
            </p>
            <dl className="wh-metrics">
              <div>
                <dt>{t("Requested quantity")}</dt>
                <dd>{amount(quantity(row), "kg")}</dd>
              </div>
              <div>
                <dt>{t("Preferred storage type")}</dt>
                <dd>
                  {t(
                    text(
                      row.preferredStorageType ||
                        row.preferred_storage_type ||
                        "Unavailable",
                    ),
                  )}
                </dd>
              </div>
              {capacity.data && (
                <div>
                  <dt>{t("Available capacity")}</dt>
                  <dd>{amount(capacity.data.availableCapacityKg, "kg")}</dd>
                </div>
              )}
            </dl>
            {!!row.notes && <p>{text(row.notes)}</p>}
            {!!(row.decisionReason || row.decision_reason) && (
              <p>
                {t("Decision reason")}:{" "}
                {text(row.decisionReason || row.decision_reason)}
              </p>
            )}
          </div>
          {isBooked && <BookingReview booking={booking.data!} row={row} manager={user?.role==="WAREHOUSE_MANAGER"}/>}
          <div className="actions">
            {inspecting && (
              <ActionForm
                title={
                  row.status === "APPROVED" ? "Receive Products" : "Inspect"
                }
                path={"/storage-requests/" + id + "/inspections"}
                fields={[
                  decimal("receivedKg", { initial: isBooked?asEntity(booking.data?.terms).quantityKg:quantity(row) }),
                  select("condition", conditionOptions),
                  ...(isBooked?[select("packagingCondition",["INTACT","DAMAGED","UNPACKAGED","UNKNOWN"],{required:false})]:[]),
                  field("accepted", { type: "boolean" }),
                  decimal("temperatureCelsius"),
                  field("notes", { type: "textarea" }),
                ]}
                compactReceipt
              />
            )}
            {user?.role === "WAREHOUSE_MANAGER" &&
              row.status === "SUBMITTED" && (
                <>
                  {accepted && (
                    <ActionForm
                      title="Approve storage"
                      path={"/storage-requests/" + id + "/decision"}
                      fixed={{ approve: true }}
                      fields={[field("reason")]}
                      compactReceipt
                    />
                  )}
                  <ActionForm
                    title="Reject request"
                    path={"/storage-requests/" + id + "/decision"}
                    fixed={{ approve: false }}
                    fields={[field("reason")]}
                    compactReceipt
                  />
                </>
              )}
          </div>
          {row.status === "APPROVED" && (
            <section className="card">
              <h2>{t("Allocation and deposit")}</h2>
              <p>
                {t("Choose a compatible unit after receiving the product.")}
              </p>
              {received ? (
                <DepositAllocation
                  transfer={!!booking.data?.sourceStockId}
                  allocatedUnit={text(booking.data?.allocatedUnitId)}
                  request={{ ...row, warehouseId: warehouseId(row) }}
                  receivedKg={check?.receivedKg ?? check?.received_kg}
                  compact
                />
              ) : (
                <p className="notice">
                  {t("Confirm physical receiving first.")}
                </p>
              )}
            </section>
          )}
          <Advanced title="Inspection history">
            <div className="wh-list">
              {inspections.data?.map((r, i) => (
                <div className="wh-line" key={r.id || i}>
                  <span>
                    {date(r.inspectedAt || r.inspected_at)} ·{" "}
                    {t(
                      r.stage === "RECEIPT" || r.stage === "RECEIVING"
                        ? "Receiving"
                        : "Inspection",
                    )}
                    <small>{text(r.notes)}</small>
                  </span>
                  <span>
                    {amount(r.receivedKg ?? r.received_kg, "kg")} ·{" "}
                    {text(r.temperatureCelsius)} °C ·{" "}
                    <Status value={r.condition} />
                  </span>
                </div>
              ))}
            </div>
          </Advanced>
          <Advanced title="Request timeline">
            <LoadState loading={history.isLoading} error={history.error} />
            {history.data?.map((r, i) => (
              <p key={i}>
                {date(r.occurredAt ?? r.occurred_at ?? r.at ?? r.created_at)} ·{" "}
                {t(
                  text(
                    r.toStatus ??
                      r.to_status ??
                      r.status ??
                      r.action ??
                      "Request",
                  ),
                )}
              </p>
            ))}
          </Advanced>
        </>
      )}
    </section>
  );
}
export function WarehouseWithdrawalDetail() {
  const { id } = useParams(),
    scope = useWarehouse(),
    { t } = useLocale(),
    products = useProductNames();
  const request = useApi<Entity>("/withdrawals/" + id, !!id),
    row = request.data;
  const batch = useApi<Entity>(
    "/batches/" + batchId(row || {}),
    !!row && !!batchId(row),
  );
  const preview = useApi<Entity>(
    "/withdrawals/" + id + "/billing-preview",
    scope.manager && !!row && row.status !== "EXECUTED",
  );
  const releases = useWarehouseRows(
    "/releases",
    { batchId: batchId(row || {}) },
    !!row && row.status === "EXECUTED" && !!batchId(row),
  );
  const [result, setResult] = useState<Entity>();
  const [intent, setIntent] = useState("");
  const saleIntent = useApi<Entity>("/sale-intents/" + intent, !!intent);
  const view = {
    ...row,
    productId: productId(row || {}) || productId(batch.data || {}),
  };
  const matching = releases.data?.find(
    (r) => (r.withdrawalId ?? r.withdrawal_id) === id,
  );
  const completed = matching || result;
  const releaseReference = completed?.releaseId ?? completed?.id;
  const version = batch.data?.version;
  return (
    <section className="wh-page">
      <Link className="wh-back" to="/warehouse/tasks?queue=release">
        ← {t("Release Products")}
      </Link>
      <PageHeading title="Withdrawal Details" description="" />
      <LoadState
        loading={request.isLoading || batch.isLoading}
        error={request.error || batch.error || preview.error}
      />
      {row && (
        <>
          <CropRow row={view} product={products.find(productId(view))} />
          <div className="card">
            <Metrics
              values={[
                ["Requested quantity", quantity(row), "kg"],
                ["Remaining stock", batch.data && remaining(batch.data), "kg"],
                ...(scope.manager
                  ? ([
                      [
                        "Estimated storage charge",
                        preview.data?.accruedUnbilledStorageBdt ??
                          preview.data?.storageBdt,
                        "money",
                      ],
                      [
                        "Outstanding Payments",
                        preview.data?.ownerWarehouseOutstandingBdt,
                        "money",
                      ],
                    ] as [string, unknown, "money"][])
                  : []),
              ]}
            />
          </div>
          {scope.manager && row.status === "SUBMITTED" && (
            <div className="actions">
              <ActionForm
                title="Approve withdrawal"
                path={"/withdrawals/" + id + "/approve"}
                omitBody
                compactReceipt
              />
              <ActionForm
                title="Reject request"
                path={"/withdrawals/" + id + "/reject"}
                fields={[field("reason")]}
                compactReceipt
              />
            </div>
          )}
          {row.status === "APPROVED" && typeof version === "number" && (
            <>
              <ActionForm
                title="Release stock"
                path={"/withdrawals/" + id + "/release"}
                fields={[decimal("quantityKg", { initial: quantity(row) })]}
                version={version}
                compactReceipt
                onDone={setResult}
                confirmation="Confirm the physical handover of the approved quantity."
              />
              <Advanced title="Confirmed direct sale">
                <label className="field">
                  {t("Select approved sale intent")}
                  <Reference
                    path="/sale-intents"
                    value={intent}
                    onChange={setIntent}
                  />
                </label>
                {saleIntent.data &&
                  (saleIntent.data.withdrawalId ??
                    saleIntent.data.withdrawal_id) === id &&
                  saleIntent.data.status === "PENDING" && (
                    <ActionForm
                      title="Execute confirmed direct sale"
                      path={"/withdrawals/" + id + "/direct-sale"}
                      fields={[
                        decimal("quantityKg", { initial: quantity(row) }),
                      ]}
                      version={version}
                      compactReceipt
                      onDone={setResult}
                    />
                  )}
              </Advanced>
            </>
          )}
          {(completed || row.status === "EXECUTED") && (
            <section className="card" role="status">
              <h2>{t("Release completed")}</h2>
              <p>
                {t("Quantity released")}:{" "}
                {amount(completed?.quantityKg ?? quantity(row), "kg")}
              </p>
              {releaseReference != null && (
                <p>
                  {t("Receipt")}: {receipt(releaseReference)} ·{" "}
                  {date(completed?.released_at ?? completed?.releasedAt)}
                </p>
              )}
            </section>
          )}
        </>
      )}
    </section>
  );
}
