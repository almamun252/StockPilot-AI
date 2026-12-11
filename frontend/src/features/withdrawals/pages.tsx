import { useState } from "react";
import { ResourcePage, QueryCard } from "@/components/resources";
import {
  ActionForm,
  decimal,
  field,
  reference,
  Reference,
} from "@/components/forms";
import {
  useSession,
  customer,
  operational,
  finance,
} from "@/features/auth/session";
import { useApi } from "@/hooks/data";
import { Card, Details } from "@/components/common";
import { instant } from "@/utils/format";
import type { Entity } from "@/types/api";
const terms = [
  decimal("revenueBdt"),
  decimal("transportBdt"),
  decimal("otherCostBdt"),
  field("buyerReference"),
];
function WithdrawalActions({ r }: { r: Entity }) {
  const { user } = useSession();
  const own = customer(user!.role),
    op = operational(user!.role);
  const batch = useApi<Entity>(`/batches/${r.batch_id}`);
  const [intent, setIntent] = useState("");
  return (
    <>
      <div className="actions">
        {user?.role === "WAREHOUSE_MANAGER" && r.status === "SUBMITTED" && (
          <>
            <ActionForm
              title="Approve"
              path={`/withdrawals/${r.id}/approve`}
              omitBody
            />
            <ActionForm
              title="Reject"
              path={`/withdrawals/${r.id}/reject`}
              fields={[field("reason")]}
            />
          </>
        )}
        {own && ["SUBMITTED", "APPROVED"].includes(String(r.status)) && (
          <ActionForm
            title="Cancel withdrawal"
            path={`/withdrawals/${r.id}/cancel`}
            omitBody
          />
        )}
        {own && r.status === "APPROVED" && (
          <ActionForm
            title="Confirm direct-sale intent"
            path={`/withdrawals/${r.id}/sale-intents`}
            fields={terms}
            confirmation="Confirm the total price and expenses. Staff must still execute the approved physical release; this intent does not reduce stock."
          />
        )}
        {op &&
          r.status === "APPROVED" &&
          typeof batch.data?.version === "number" && (
            <>
              <ActionForm
                title="Release stock"
                path={`/withdrawals/${r.id}/release`}
                fields={[decimal("quantityKg", { initial: r.quantityKg })]}
                version={batch.data.version}
                confirmation="Confirm physical release of exactly the approved quantity. Stock, capacity, billing and history change atomically."
              />
              <ActionForm
                title="Execute confirmed direct sale"
                path={`/withdrawals/${r.id}/direct-sale`}
                fields={[decimal("quantityKg", { initial: r.quantityKg })]}
                version={batch.data.version}
                confirmation="Execute only an existing owner-confirmed pending intent. This releases stock and records the linked sale together."
              />
            </>
          )}
      </div>
      {finance(user!.role) && (
        <QueryCard
          title="Withdrawal billing preview"
          path={`/withdrawals/${r.id}/billing-preview`}
        />
      )}
      <Card title="Existing direct-sale intent">
        <label>
          Intent reference
          <input
            value={intent}
            onChange={(e) => setIntent(e.target.value)}
            placeholder="Paste the confirmed intent ID"
          />
        </label>
        {intent && (
          <>
            <QueryCard
              title="Intent details"
              path={`/sale-intents/${encodeURIComponent(intent)}`}
            />
            {own && (
              <ActionForm
                title="Cancel pending intent"
                path={`/sale-intents/${encodeURIComponent(intent)}/cancel`}
                omitBody
              />
            )}
          </>
        )}
      </Card>
    </>
  );
}
export function WithdrawalsPage() {
  const { user } = useSession();
  return (
    <ResourcePage
      title="Withdrawals"
      description="Customer requests and manager decisions remain separate from actual physical release."
      path="/withdrawals"
      array
      canCreate={customer(user!.role)}
      fields={[reference("batchId", "/batches"), decimal("quantityKg")]}
      columns={["id", "batch_id", "quantityKg", "status", "requested_at"].map(
        (key) => ({ key }),
      )}
      filters={[
        {
          name: "status",
          options: [
            "SUBMITTED",
            "APPROVED",
            "REJECTED",
            "EXECUTED",
            "CANCELLED",
          ],
        },
        { name: "warehouseId", label: "Warehouse" },
      ]}
      detail={(r) => <WithdrawalActions r={r} />}
    />
  );
}
export function ReleasesPage() {
  const { user } = useSession();
  return (
    <ResourcePage
      title="Releases"
      description="Eligible released quantities and immutable physical release evidence. Subsequent sales do not change warehouse stock."
      path="/releases"
      array
      columns={[
        "id",
        "batch_id",
        "quantityKg",
        "eligibleUnsoldKg",
        "released_at",
      ].map((key) => ({ key }))}
      filters={[
        { name: "warehouseId", label: "Warehouse" },
        { name: "batchId", label: "Batch" },
      ]}
      detail={(r) => (
        <>
          {customer(user!.role) && r.eligibleUnsoldKg !== "0.000" && (
            <ActionForm
              title="Record sale"
              path="/sales"
              fixed={{ releaseId: r.id }}
              fields={[
                decimal("quantityKg"),
                ...terms,
                field("soldAt", { type: "instant" }),
              ]}
              confirmation="Record an actual sale against this release. The server allocates remaining eligible quantity and costs; warehouse stock is not deducted again."
            />
          )}
        </>
      )}
    />
  );
}
export function SalesPage() {
  const { user } = useSession();
  return (
    <>
      <QueryCard
        title="Realized customer sales summary"
        path="/sales-summary"
      />
      <ResourcePage
        title="Sales"
        description="Actual recorded sale proceeds and allocated costs. Missing handling attribution remains incomplete rather than a fabricated zero."
        path="/sales"
        array
        canCreate={customer(user!.role)}
        fields={[
          reference("releaseId", "/releases"),
          decimal("quantityKg"),
          ...terms,
          field("soldAt", { type: "instant" }),
        ]}
        columns={[
          "id",
          "origin",
          "quantityKg",
          "revenueBdt",
          "storageCostBdt",
          "realizedProfitBdt",
          "sold_at",
        ].map((key) => ({ key }))}
        filters={[
          { name: "warehouseId", label: "Warehouse" },
          { name: "batchId", label: "Batch" },
        ]}
      />
    </>
  );
}
