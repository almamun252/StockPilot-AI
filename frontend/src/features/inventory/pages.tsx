import {useLocale} from "@/i18n/provider";
import {ProductImage} from "@/features/v7/ProductImage";
import { useState } from "react";
import {
  useSession,
  customer,
  finance,
  operational,
} from "@/features/auth/session";
import { ResourcePage, QueryCard } from "@/components/resources";
import {
  ActionForm,
  field,
  decimal,
  reference,
  select,
  Reference,
} from "@/components/forms";
import {
  PageHeading,
  Card,
  Details,
  ErrorPanel,
  Loading,
} from "@/components/common";
import { useApi } from "@/hooks/data";
import type { Entity, Page } from "@/types/api";
import { rows } from "@/api/client";
export function RequestsPage() {
  const { user } = useSession();
  const own = customer(user!.role),
    op = operational(user!.role),
    manager = user?.role === "WAREHOUSE_MANAGER";
  const fields = [
    reference("productId", "/products"),
    reference("warehouseId", "/warehouses"),
    decimal("quantityKg"),
    ...(user?.role === "FARMER"
      ? [field("harvestOn", { type: "date" })]
      : [field("supplierLotReference")]),
    field("notes", { type: "textarea", required: false }),
    decimal("estimatedInitialCostBdt", { required: false }),
    field("intendedStorageDays", { type: "integer", required: false, min: 1 }),
  ];
  return (
    <ResourcePage
      title="Requests"
      description="Request → inspection → decision → allocation → receiving → deposit. Requests and approvals reserve no space."
      path="/storage-requests"
      canCreate={own}
      fields={fields}
      createFixed={{ ownProduce: user?.role === "FARMER" }}
      columns={[
        "id",
        "productId",
        "warehouseId",
        "quantityKg",
        "status",
        "submittedAt",
      ].map((key) => ({ key }))}
      filters={[
        {
          name: "status",
          options: [
            "SUBMITTED",
            "APPROVED",
            "REJECTED",
            "DEPOSITED",
            "CANCELLED",
          ],
        },
      ]}
      detail={(r) => (
        <>
          <div className="actions">
            {op && ["SUBMITTED", "APPROVED"].includes(String(r.status)) && (
              <ActionForm
                title="Record inspection"
                path={`/storage-requests/${r.id}/inspections`}
                fields={[
                  decimal("receivedKg"),
                  select("condition", ["GOOD", "AT_RISK", "SPOILED"]),
                  field("accepted", { type: "boolean" }),
                  decimal("temperatureCelsius"),
                  field("notes", { type: "textarea" }),
                ]}
              />
            )}{" "}
            {manager && r.status === "SUBMITTED" && (
              <ActionForm
                title="Approve or reject"
                path={`/storage-requests/${r.id}/decision`}
                fields={[
                  field("approve", { type: "boolean" }),
                  field("reason"),
                ]}
              />
            )}{" "}
            {own && ["SUBMITTED", "APPROVED"].includes(String(r.status)) && (
              <ActionForm
                title="Cancel request"
                path={`/storage-requests/${r.id}/cancel`}
                fields={[field("reason")]}
              />
            )}
          </div>
          <QueryCard
            title="Request timeline"
            path={`/storage-requests/${r.id}/history`}
          />
          <QueryCard
            title="Inspection history"
            path={`/storage-requests/${r.id}/inspections`}
          />
          {op && r.status === "APPROVED" && (
            <>
              <QueryCard
                title="Eligible storage allocation"
                path={`/storage-requests/${r.id}/allocations`}
              />
              <DepositAllocation request={r} />
            </>
          )}
        </>
      )}
    />
  );
}
export function BatchExtras({ r }: { r: Entity }) {
  const { user } = useSession();
  return (
    <>
      <ProductImage productId={r.productId || r.product_id} className="v7-advice-image"/>
      <QueryCard
        title="Stock movement history"
        path={`/batches/${r.id}/movements`}
      />
      <QueryCard title="Quality assessment" path={`/batches/${r.id}/risk`} />
      {finance(user!.role) && (
        <QueryCard
          title="Storage charge estimate"
          path={`/batches/${r.id}/charge-estimate`}
        />
      )}
      <div className="actions">
        {customer(user!.role) && r.status === "ACTIVE" && (
          <ActionForm
            title="Request withdrawal"
            path="/withdrawals"
            fixed={{ batchId: r.id }}
            fields={[decimal("quantityKg")]}
            confirmation="Request a full or partial quantity. Approval alone does not deduct stock."
          />
        )}
      </div>
    </>
  );
}
export function InventoryPage() {
  return (
    <ResourcePage
      title="Inventory"
      description="Traceable lots, remaining quantities and immutable lifetime storage-rate snapshots."
      path="/batches"
      columns={[
        "id",
        "productId",
        "warehouseId",
        "remainingQuantityKg",
        "status",
        "expiresOn",
      ].map((key) => ({ key }))}
      filters={[
        { name: "status", options: ["ACTIVE", "EMPTY"] },
        { name: "warehouseId", label: "Warehouse" },
      ]}
      detail={(r) => <BatchExtras r={r} />}
    />
  );
}
export function MovementsPage() {
  return (
    <ResourcePage
      title="Movements"
      description="Committed physical deposit and release history. Recorded sales never deduct stock a second time."
      path="/stock-movements"
      columns={[
        "kind",
        "batchId",
        "quantityKg",
        "operatorId",
        "occurredAt",
      ].map((key) => ({ key }))}
      filters={[{ name: "warehouseId", label: "Warehouse" }]}
    />
  );
}
export function QualityPage() {
  const { user } = useSession();
  const [batch, setBatch] = useState(
    () => new URLSearchParams(location.search).get("batch") || "",
  );
  return (
    <>
      <PageHeading
        title="Quality"
        description="Configured operational assessments, not scientifically validated food-safety predictions."
      />
      <Card title="Choose inventory">
        <Reference path="/batches" value={batch} onChange={setBatch} />
      </Card>
      {batch && (
        <>
          <div className="two-col">
            <QueryCard
              title="Configured risk assessment"
              path={`/batches/${batch}/risk`}
            />
            <QueryCard
              title="Batch and storage snapshot"
              path={`/batches/${batch}`}
            />
          </div>
          {operational(user!.role) && (
            <div className="actions">
              <ActionForm
                title="Record inspection"
                path={`/batches/${batch}/quality-inspections`}
                fields={[
                  select("condition", ["GOOD", "AT_RISK", "SPOILED"]),
                  decimal("temperatureCelsius"),
                  field("remainingShelfDays", { type: "integer", min: 0 }),
                  decimal("observedDamagedKg"),
                  field("reviewOn", { type: "date", required: false }),
                  field("notes", { type: "textarea" }),
                ]}
                confirmation="Record actual inspection observations. This does not dispose of goods or reduce inventory."
              />
              <ActionForm
                title="Evaluate monitoring alerts"
                path={`/batches/${batch}/monitoring-check`}
                omitBody
                confirmation="Evaluate configured monitoring rules and create supported notifications. No stock changes occur."
              />
            </div>
          )}
          <QueryCard
            title="Quality inspection history"
            path={`/batches/${batch}/quality-inspections`}
            table
          />
        </>
      )}
    </>
  );
}

export function DepositAllocation({ request, compact = false, receivedKg, transfer = false, allocatedUnit }: { request: Entity; compact?: boolean; receivedKg?: unknown; transfer?: boolean; allocatedUnit?: string }) {
  const {t} = useLocale();
  const allocation = useApi<Entity>(
    `/storage-requests/${request.id}/allocations`,
  );
  const units = useApi<Page<Entity>>(
    `/storage-units?warehouseId=${request.warehouseId}&size=100`,
  );
  const eligible = (
    Array.isArray(allocation.data?.items)
      ? (allocation.data.items as Entity[])
      : []
  ).filter((u) => u.eligible === true && (!allocatedUnit || u.unitId === allocatedUnit));
  const options = eligible.map((u) => String(u.unitId));
  const optionLabels = Object.fromEntries(
    eligible.map((u) => [
      String(u.unitId),
      `${rows(units.data).find((v) => v.id === u.unitId)?.code || t("Storage unit")} · ${u.availableCapacityKg} ${t("kg available")}`,
    ]),
  );
  return (
    <>
      <ErrorPanel error={allocation.error} />
      {options.length > 0 ? (
        <ActionForm
          key={options.join(",")}
          title="Confirm deposit"
          compactReceipt={compact}
          path="/deposits"
          fixed={{ requestId: request.id, ...(transfer ? {initialCostBdt: "0.00"} : {}) }}
          fields={[
            select("unitId", options, {
              optionLabels,
              initial: allocation.data?.suggestedUnitId,
            }),
            decimal("acceptedKg", {initial: receivedKg}),
            ...(transfer ? [] : [decimal("initialCostBdt")]),
            field("expiresOn", { type: "date" }),
          ]}
          confirmation="Confirm the actual received quantity, lot cost, compatible unit and expiry. This creates physical stock and starts billing. Space is rechecked atomically at confirmation."
        />
      ) : (
        <p className="notice">
          {t("No compatible unit is available for these goods.")}
        </p>
      )}
    </>
  );
}
