import {receipt} from "@/components/lookup";
import { useState } from "react";
import { useLocale } from "@/i18n/provider";
import { useSession } from "@/features/auth/session";
import { ResourcePage, QueryCard } from "@/components/resources";
import {
  ActionForm,
  field,
  decimal,
  reference,
  Reference,
} from "@/components/forms";
import { ReadReport } from "@/components/reports";
import { Card, DataTable, Details } from "@/components/common";
import { Button } from "@/components/ui/button";
import { params } from "@/api/client";
import type { Entity } from "@/types/api";
export function InvoiceView({ r, actionsOnly = false }: { r: Entity; actionsOnly?: boolean }) {
  const { user } = useSession();
  const {t}=useLocale();
  const manager = user?.role === "WAREHOUSE_MANAGER";
  return (
    <>
      {!actionsOnly && <section className="invoice-print">
        <div className="invoice-brand">
          <strong>StockPilot AI</strong>
          <span>STORAGE INVOICE · BDT</span>
        </div>
        <h2>Invoice {receipt(r.id)}</h2>
        <Details data={r} omit={["items", "payments"]} />
        <h3>Invoice items</h3>
        <DataTable
          data={Array.isArray(r.items) ? (r.items as Entity[]) : []}
          columns={["description", "kind", "amountBdt"].map((key) => ({ key }))}
        />
        <h3>Payment history</h3>
        <DataTable
          data={Array.isArray(r.payments) ? (r.payments as Entity[]) : []}
          columns={["paidAt", "amountBdt", "receiptReference"].map((key) => ({
            key,
          }))}
        />
      </section>}
      <div className="actions no-print">
        {import.meta.env.VITE_STOCKPILOT_MOBILE !== "true" && <Button variant="secondary" onClick={() => window.print()}>
          {t("Print invoice")}
        </Button>}
        {manager && r.status === "DRAFT" && (
          <>
            <ActionForm
              title="Add approved fee" compactReceipt={actionsOnly}
              path={`/invoices/${r.id}/items`}
              fields={[field("description"), decimal("handlingAmountBdt")]}
            />
            <ActionForm
              title="Issue invoice" compactReceipt={actionsOnly}
              path={`/invoices/${r.id}/issue`}
              omitBody
              confirmation="Issue this draft and retain its items permanently. Issued invoices cannot be edited or voided through the current API."
            />
          </>
        )}
        {manager && r.status === "ISSUED" && (
          <ActionForm
            title="Record payment" compactReceipt={actionsOnly}
            path={`/invoices/${r.id}/payments`}
            fields={[decimal("amountBdt"), field("receiptReference")]}
            confirmation="Record an actual manual receipt. This does not charge a payment gateway. Use a unique receipt reference."
          />
        )}
      </div>
    </>
  );
}
export function BillingPage() {
  const { user } = useSession();
  const manager = user?.role === "WAREHOUSE_MANAGER";
  if (user?.role === "SYSTEM_ADMIN")
    return (
      <>
        <QueryCard
          title="Administrative financial summary"
          path="/financial-summary"
        />
        <p className="notice">
          Only aggregate administrative financial data is authorized. Customer
          invoices remain private.
        </p>
      </>
    );
  return (
    <>
      <QueryCard
        title="Financial summary · warehouse charges, not customer sales revenue"
        path="/financial-summary"
      />
      {manager && (
        <Card title="Billing operations">
          <div className="actions">
            <ActionForm
              title="Create draft invoice"
              path="/invoices"
              fields={[
                field("ownerId", {
                  hint: "Choose a customer associated with your assigned warehouses.",
                }),
                reference("warehouseId", "/warehouses"),
              ]}
            />
            <ActionForm
              title="Run storage billing"
              path="/billing-runs"
              fields={[
                reference("warehouseId", "/warehouses"),
                field("cutoff", { type: "instant" }),
              ]}
              confirmation="Close eligible storage segments and issue owner-grouped invoices. This is a financial operation, not a preview."
            />
          </div>
          <ReadReport
            title="Preview billing before issuing"
            fields={[
              reference("warehouseId", "/warehouses"),
              field("cutoff", { type: "instant" }),
            ]}
            path={(v) => "/billing-preview" + params(v)}
          />
        </Card>
      )}
      <ResourcePage
        title="Billing"
        description="Exact invoice items, payment receipts and outstanding obligations. Unpaid balances do not silently block approved releases."
        path="/invoices"
        array
        columns={[
          "id",
          "status",
          "paymentState",
          "totalBdt",
          "paidBdt",
          "outstandingBdt",
        ].map((key) => ({ key }))}
        filters={[{ name: "warehouseId", label: "Warehouse" }]}
        detail={(r) => <InvoiceView r={r} />}
      />
    </>
  );
}
