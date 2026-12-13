import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { PageHeading } from "@/components/common";
import { ActionForm, decimal, field, select } from "@/components/forms";
import { receipt } from "@/components/lookup";
import { InvoiceView } from "@/features/billing/pages";
import { params } from "@/api/client";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { amount, date, today } from "@/utils/format";
import type { Entity } from "@/types/api";
import {
  EmptyWarehouse,
  LoadState,
  Metrics,
  ownerId,
  Status,
  useWarehouse,
  useWarehouseRows,
  WarehouseSelector,
  WarehousePerson,
} from "./shared";

const tabs = ["Overview", "Bills", "Payments", "Expenses"];
const entries = (value: unknown) =>
  Array.isArray(value) ? (value as Entity[]) : [];
export function WarehouseAccounts() {
  const scope = useWarehouse(),
    { t } = useLocale(),
    [tab, setTab] = useState(tabs[0]),
    [invoice, setInvoice] = useState("");
  const financial = useApi<Entity>(
    "/financial-summary" + params({ warehouseId: scope.id }),
    !!scope.id,
  );
  const business = useApi<Entity>(
    "/v3/warehouses/" + scope.id + "/business",
    scope.owner,
  );
  const bills = useWarehouseRows(
    "/invoices",
    { warehouseId: scope.id },
    !!scope.id && (tab === "Bills" || tab === "Payments"),
  );
  const selected = bills.data?.some((row) => row.id === invoice) ? invoice : "";
  const payments = useApi<Entity>(
    "/invoices/" + selected,
    tab === "Payments" && !!selected,
  );
  return (
    <section className="wh-page">
      <PageHeading title="Warehouse Accounts" description="" />
      <WarehouseSelector scope={scope} />
      <div
        className="v7-chips"
        role="group"
        aria-label={t("Warehouse Accounts")}
      >
        {tabs.map((name) => (
          <button
            key={name}
            aria-pressed={tab === name}
            onClick={() => setTab(name)}
          >
            {t(name)}
          </button>
        ))}
      </div>
      <LoadState
        loading={
          scope.workspace.isLoading ||
          financial.isLoading ||
          business.isLoading ||
          bills.isLoading ||
          payments.isLoading
        }
        error={
          scope.workspace.error ||
          financial.error ||
          business.error ||
          bills.error ||
          payments.error
        }
      />
      {!scope.id && !scope.workspace.isLoading && (
        <EmptyWarehouse message="No warehouse is assigned to your account" />
      )}
      {scope.id && tab === "Overview" && (
        <>
          <section className="wh-summary">
            <Metrics
              values={[
                ["Total Billed", financial.data?.issuedBdt, "money"],
                ["Received Payments", financial.data?.collectedBdt, "money"],
                [
                  "Outstanding Payments",
                  financial.data?.outstandingBdt,
                  "money",
                ],
                [
                  "Operating Expenses",
                  business.data?.recordedOperatingExpensesBdt,
                  "money",
                ],
                [
                  "Net Cash Result",
                  business.data?.recordedCashOperatingResultBdt,
                  "money",
                ],
              ]}
            />
          </section>
          {scope.owner && (
            <p>
              {t("Net cash is received payments minus recorded paid expenses.")}
            </p>
          )}
        </>
      )}
      {scope.id && tab === "Bills" && (
        <>
          <div className="wh-list">
            {bills.data?.map((row) => (
              <Link
                className="wh-line"
                key={row.id}
                to={"/warehouse/invoices/" + row.id}
              >
                <span>
                  <strong>
                    {t("Invoice")} {receipt(row.id)}
                  </strong>
                  <small>
                    <WarehousePerson id={ownerId(row)} />
                  </small>
                </span>
                <span>
                  <strong>{amount(row.totalBdt ?? row.amountBdt)}</strong>
                  <small>
                    <Status value={row.status} />
                  </small>
                </span>
              </Link>
            ))}
          </div>
          {bills.data?.length === 0 && (
            <EmptyWarehouse message="No invoices for this warehouse" />
          )}
          <Link
            className="wh-back"
            to={
              "/warehouse/accounts/advanced" + params({ warehouseId: scope.id })
            }
          >
            {t("Invoice and billing tools")}
          </Link>
        </>
      )}
      {scope.id && tab === "Payments" && (
        <>
          {!!bills.data?.length && (
            <label className="field">
              {t("Invoice")}
              <select
                value={selected}
                onChange={(e) => setInvoice(e.target.value)}
              >
                <option value="">{t("Select an invoice")}</option>
                {bills.data.map((row) => (
                  <option key={row.id} value={row.id}>
                    {receipt(row.id)}
                  </option>
                ))}
              </select>
            </label>
          )}
          <PaymentList invoice={payments.data} />
          {bills.data?.length === 0 && (
            <EmptyWarehouse message="No invoices for this warehouse" />
          )}
        </>
      )}
      {scope.id &&
        tab === "Expenses" &&
        (scope.owner ? (
          <>
            <ActionForm
              title="Record warehouse operating expense"
              path={"/v3/warehouses/" + scope.id + "/expenses"}
              fields={[
                select("category", [
                  "ELECTRICITY",
                  "STAFF",
                  "MAINTENANCE",
                  "EQUIPMENT",
                  "RENT",
                  "CLEANING",
                  "TRANSPORT",
                  "OTHER",
                ]),
                decimal("amountBdt"),
                field("spentOn", { type: "date", max: today() }),
                field("description", { required: false }),
              ]}
              initial={{ spentOn: today() }}
              compactReceipt
            />
            <div className="wh-list">
              {entries(business.data?.expenses).map((row, i) => (
                <article className="wh-line" key={row.id ?? i}>
                  <span>
                    {t(String(row.category))}
                    <small>{date(row.spentOn ?? row.spent_on)}</small>
                    {!!row.description && (
                      <small>{String(row.description)}</small>
                    )}
                  </span>
                  <strong>{amount(row.amountBdt)}</strong>
                </article>
              ))}
            </div>
            {business.data && !entries(business.data.expenses).length && (
              <EmptyWarehouse message="No paid expenses recorded" />
            )}
          </>
        ) : (
          <EmptyWarehouse message="Only the warehouse owner can view paid expenses" />
        ))}
    </section>
  );
}
function PaymentList({ invoice }: { invoice?: Entity }) {
  const { t } = useLocale();
  if (!invoice) return null;
  const payments = entries(invoice.payments);
  return payments.length ? (
    <div className="wh-list">
      {payments.map((row, i) => (
        <article className="wh-line" key={row.id ?? i}>
          <span>
            {String(
              row.receiptReference ?? row.receipt_reference ?? t("Payment"),
            )}
            <small>{date(row.paidAt ?? row.paid_at)}</small>
          </span>
          <strong>{amount(row.amountBdt)}</strong>
        </article>
      ))}
    </div>
  ) : (
    <EmptyWarehouse message="No payments recorded" />
  );
}
export function WarehouseInvoice() {
  const { id } = useParams(),
    { t } = useLocale(),
    invoice = useApi<Entity>("/invoices/" + id, !!id),
    row = invoice.data;
  return (
    <section className="wh-page">
      <Link className="wh-back" to="/warehouse/accounts">
        ← {t("Warehouse Accounts")}
      </Link>
      <PageHeading title="Invoice" description="" />
      <LoadState loading={invoice.isLoading} error={invoice.error} />
      {row && (
        <>
          <div className="invoice-print wh-invoice">
            <section className="card wh-context">
              <h2>
                {t("Invoice")} {receipt(row.id)}
              </h2>
              <p>
                <WarehousePerson id={ownerId(row)} /> ·{" "}
                <Status value={row.status} />
              </p>
              <Metrics
                values={[
                  ["Total Billed", row.totalBdt ?? row.amountBdt, "money"],
                  ["Received Payments", row.paidBdt, "money"],
                  ["Outstanding Payments", row.outstandingBdt, "money"],
                ]}
              />
            </section>
            <section>
              <h2>{t("Invoice items")}</h2>
              <div className="wh-list">
                {entries(row.items).map((item, i) => (
                  <article className="wh-line" key={item.id ?? i}>
                    <span>
                      {String(item.description ?? t(String(item.kind)))}
                    </span>
                    <strong>{amount(item.amountBdt)}</strong>
                  </article>
                ))}
              </div>
            </section>
            <section>
              <h2>{t("Payment history")}</h2>
              <PaymentList invoice={row} />
            </section>
          </div>
          <InvoiceView r={row} actionsOnly />
        </>
      )}
    </section>
  );
}
