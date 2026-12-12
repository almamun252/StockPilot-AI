import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import {
  Card,
  PageHeading,
  Stat,
  ErrorPanel,
  Loading,
  Badge,
  Details,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { useCatalog, Field, native } from "./shared";
import { Advanced, TextLink } from "@/features/workspace/shared";
import { FriendlyReference } from "@/components/lookup";
import { params } from "@/api/client";
import { amount, date } from "@/utils/format";
import type { Entity } from "@/types/api";
export function AccountsV4() {
  const { t } = useLocale(),
    catalog = useCatalog(),
    [query, setQuery] = useSearchParams(),
    [from, setFrom] = useState(""),
    [to, setTo] = useState(""),
    [filter, setFilter] = useState({ from: "", to: "" });
  const data = useApi<Entity>("/v4/accounts" + params(filter));
  const tab = query.get("tab") || "overview",
    view = data.data;
  return (
    <>
      <PageHeading
        title="My Accounts"
        description="Completed sales, recorded costs and warehouse bills."
      />
      <div className="page-tabs">
        {[
          ["overview", "Overview"],
          ["transactions", "Transactions"],
          ["bills", "Bills"],
        ].map(([key, label]) => (
          <button
            key={key}
            className={tab === key ? "selected" : ""}
            onClick={() => setQuery({ tab: key })}
          >
            {t(label)}
          </button>
        ))}
      </div>
      {tab !== "bills" && (
        <Advanced title="Filter by date">
          <form
            className="v4-market-controls"
            onSubmit={(e) => {
              e.preventDefault();
              setFilter({ from, to });
            }}
          >
            <Field
              label="From date"
              type="date"
              value={from}
              onChange={setFrom}
            />
            <Field label="To date" type="date" value={to} onChange={setTo} />
            <Button type="submit">{t("Apply")}</Button>
          </form>
        </Advanced>
      )}
      <ErrorPanel error={data.error} />
      {data.isLoading ? (
        <Loading />
      ) : (
        view && (
          <>
            {tab === "overview" ? (
              <>
                <Card title="Realized Profit">
                  <strong className="product-quantity">
                    {amount(view.profitBdt)}
                  </strong>
                  {!view.costsComplete && (
                    <p className="notice">
                      {t(
                        "Some costs are unknown. Complete profit cannot be shown.",
                      )}
                    </p>
                  )}
                  <p>
                    {t(
                      "Only completed sales are included. Future estimates are separate.",
                    )}
                  </p>
                </Card>
                <div className="stats-grid">
                  <Stat
                    note=""
                    title="Total sales revenue"
                    value={amount(view.revenueBdt)}
                  />
                  <Stat
                    note=""
                    title="Total allocated costs"
                    value={amount(view.allocatedCostsBdt)}
                  />
                  <Stat
                    note=""
                    title="Outstanding Bill"
                    value={amount(view.outstandingBdt)}
                  />
                  <Stat
                    note=""
                    title="Recorded paid bills"
                    value={amount(view.paidBillsBdt)}
                  />
                </div>
                <p className="muted">
                  {t(
                    "Bill balances show all dates. Date filters apply to sales and transactions.",
                  )}
                </p>
                <div className="product-grid">
                  {(view.products as Entity[]).map((row) => (
                    <Card
                      key={String(row.productId)}
                      title={String(
                        catalog.products.find((p) => p.id === row.productId)
                          ?.name || t("Product"),
                      )}
                    >
                      <p>
                        {t("Sales revenue")}: {amount(row.revenueBdt)}
                      </p>
                      <p>
                        {t("Realized Profit")}: {amount(row.profitBdt)}
                      </p>
                    </Card>
                  ))}
                </div>
              </>
            ) : tab === "transactions" ? (
              <div className="v4-ledger">
                {(view.transactions as Entity[]).map((row) => (
                  <details
                    className="card"
                    key={String(row.type) + row.id}
                    open={query.get("transaction") === row.id}
                  >
                    <summary>
                      <strong>
                        {t(String(row.type))} ·{" "}
                        {String(
                          catalog.products.find((p) => p.id === row.productId)
                            ?.name || t("Product"),
                        )}
                      </strong>
                      <span>
                        {amount(row.amountBdt)} · {date(row.date)}
                      </span>
                    </summary>
                    <p>
                      {t("Quantity")}: {amount(row.quantityKg, "kg")}
                    </p>
                    {row.type === "SALE" && (
                      <p>
                        {t("Realized Profit")}: {amount(row.profitBdt)}
                      </p>
                    )}
                    {!!row.stockId && (
                      <TextLink to={"/product/OWNED/" + row.stockId}>
                        {t("View Product")}
                      </TextLink>
                    )}
                  </details>
                ))}
                {!(view.transactions as Entity[]).length && (
                  <p>{t("No transactions in this period")}</p>
                )}
              </div>
            ) : (
              <>
                <p className="notice">
                  {t(
                    "Payments are recorded by the warehouse team. This app does not accept online payments.",
                  )}
                </p>
                <div className="product-grid">
                  {(view.bills as Entity[]).map((row) => (
                    <Card key={String(row.id)} title={t("Warehouse bill")}>
                      <h3>
                        <FriendlyReference
                          kind="warehouse"
                          value={row.warehouseId || row.warehouse_id}
                        />
                      </h3>
                      <Badge value={row.paymentState} />
                      <p>
                        {t("Total amount")}: {amount(row.totalBdt)}
                      </p>
                      <p>
                        {t("Amount paid")}: {amount(row.paidBdt)}
                      </p>
                      <strong>
                        {t("Outstanding Bill")}: {amount(row.outstandingBdt)}
                      </strong>
                      <p>
                        {date(
                          row.issuedAt ||
                            row.issued_at ||
                            row.createdAt ||
                            row.created_at,
                        )}
                      </p>
                      <Advanced title="Bill details and payments">
                        {(row.items as Entity[] | undefined)?.map((item) => (
                          <p key={String(item.id)}>
                            {String(item.description)} ·{" "}
                            {amount(item.amountBdt)}
                          </p>
                        ))}
                        {(row.payments as Entity[] | undefined)?.map(
                          (payment) => (
                            <p key={String(payment.id)}>
                              {date(payment.paidAt || payment.paid_at)} ·{" "}
                              {amount(payment.amountBdt)} ·{" "}
                              {String(
                                payment.receiptReference ||
                                  payment.receipt_reference,
                              )}
                            </p>
                          ),
                        )}
                      </Advanced>
                      {!native && (
                        <Button
                          variant="secondary"
                          onClick={() => window.print()}
                        >
                          {t("Print")}
                        </Button>
                      )}
                    </Card>
                  ))}
                </div>
                {!(view.bills as Entity[]).length && (
                  <Card>
                    <p>{t("No warehouse bills yet")}</p>
                  </Card>
                )}
              </>
            )}
          </>
        )
      )}
      <Advanced title="More financial reports"><TextLink to="/reports">{t("Detailed Reports")}</TextLink><TextLink to="/sales">{t("Registered warehouse sales")}</TextLink></Advanced>
    </>
  );
}
