import { useState } from "react";
import { Link } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useSession } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import {
  ActionForm,
  Fields,
  field,
  select,
  decimal,
  reference,
  payload,
} from "@/components/forms";
import {
  PageHeading,
  Card,
  Stat,
  DataTable,
  Details,
  ErrorPanel,
  Badge,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { Choice } from "@/features/workspace/customer";
import { TextLink, useCommand, Advanced } from "@/features/workspace/shared";
import { useLocalizedValidation } from "@/hooks/validation";
import { amount, today } from "@/utils/format";
import type { Entity } from "@/types/api";
import { CarePanel, useOwnedWorkspace } from "./shared";
export function OwnerWorkspace() {
  const { t } = useLocale();
  return (
    <Card title="Your two business areas">
      <div className="goal-grid">
        <TextLink to="/my-business">{t("My Product Business")}</TextLink>
        <TextLink to="/warehouse-business">{t("My Warehouse Business")}</TextLink>
        <TextLink to="/add-products">{t("Add Products")}</TextLink>
      </div>
      <p>
        {t(
          "Your product trading profit and warehouse storage receipts are separate. Customer product sales are never warehouse revenue.",
        )}
      </p>
    </Card>
  );
}
export function OwnershipAdmin() {
  const [warehouse, setWarehouse] = useState("");
  return (
    <Card title="Explicit warehouse ownership">
      <p>
        Choose the active manager already assigned to the warehouse. This grants
        ownership explicitly; it does not make every manager an owner.
      </p>
      <Choice
        required
        label="Warehouse"
        path="/warehouses"
        value={warehouse}
        onChange={setWarehouse}
      />
      {warehouse && (
        <ActionForm
          title="Assign warehouse business owner"
          path={"/v3/warehouses/" + warehouse + "/ownership"}
          fields={[
            reference("ownerId", "/users", {
              label: "Assigned warehouse manager",
            }),
          ]}
        />
      )}
    </Card>
  );
}
export function WarehouseBusinessPage() {
  const { t } = useLocale();
  const { user } = useSession();
  const workspace = useOwnedWorkspace();
  const [selected, setSelected] = useState("");
  const warehouse = selected || String(workspace.data?.warehouses[0]?.id || "");
  const data = useApi<Entity>(
    warehouse ? "/v3/warehouses/" + warehouse + "/business" : "",
    !!warehouse,
  );
  const summary = data.data;
  return (
    <>
      <PageHeading
        title="Warehouse Business"
        description="Storage income and paid operating expenses. Product trading results are kept in My Product Business."
      />
      <OwnerWorkspace />
      {user?.role === "SYSTEM_ADMIN" ? (
        <OwnershipAdmin />
      ) : (
        <>
          <label>
            {t("My commercial warehouse")}
            <select
              value={warehouse}
              onChange={(e) => setSelected(e.target.value)}
            >
              <option value="">{t("Choose")}</option>
              {workspace.data?.warehouses.map((row) => (
                <option key={String(row.id)} value={String(row.id)}>
                  {String(row.name)}
                </option>
              ))}
            </select>
          </label>
          {!warehouse && (
            <Card>
              <p>
                {t(
                  "An administrator must explicitly assign warehouse ownership to an active assigned manager.",
                )}
              </p>
            </Card>
          )}
          <ErrorPanel error={data.error || workspace.error} />
          {warehouse && <div className="goal-grid">{[["/requests?status=SUBMITTED&warehouseId="+warehouse,"Review Requests"],["/requests?status=APPROVED&warehouseId="+warehouse,"Receive Products"],["/withdrawals?status=APPROVED&warehouseId="+warehouse,"Release Products"],["/inventory?warehouseId="+warehouse,"View Stored Goods"],["#warehouse-expense","Record Expense"],["/billing?warehouseId="+warehouse,"Warehouse accounts"]].map(([to,label])=><TextLink key={label} to={to}>{t(label)}</TextLink>)}</div>}
          {summary && (
            <>
              <div className="stats-grid">
                <Stat
                  note={t("Recorded values")}
                  title="Invoiced storage revenue"
                  value={amount(summary.invoicedStorageRevenueBdt)}
                />
                <Stat
                  note={t("Recorded values")}
                  title="Received storage payments"
                  value={amount(summary.receivedStoragePaymentsBdt)}
                />
                <Stat
                  note={t("Recorded values")}
                  title="Outstanding invoices"
                  value={amount(summary.outstandingReceivablesBdt)}
                />
                <Stat
                  note={t("Recorded values")}
                  title="Recorded operating expenses"
                  value={amount(summary.recordedOperatingExpensesBdt)}
                />
              </div>
              <Card title="Recorded warehouse cash result">
                <strong className="product-quantity">
                  {amount(summary.recordedCashOperatingResultBdt)}
                </strong>
                <p className="notice">
                  {t(
                    "Cash receipts minus recorded paid operating expenses. Expense completeness is not certified; this is not complete business profit.",
                  )}
                </p>
                <div id="warehouse-expense"/><ActionForm
                  title="Record warehouse operating expense"
                  path={"/v3/warehouses/" + warehouse + "/expenses"}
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
                />
                <DataTable
                  data={summary.expenses as Entity[]}
                  columns={[
                    "category",
                    "amountBdt",
                    "spent_on",
                    "description",
                  ].map((key) => ({ key }))}
                />
              </Card>
              <Card title="Capacity and utilization">
                <DataTable
                  data={summary.units as Entity[]}
                  columns={[
                    "name",
                    "capacityKg",
                    "occupiedKg",
                    "availableKg",
                  ].map((key) => ({ key }))}
                />
                <ActionForm
                  title="Add owned warehouse storage unit"
                  path="/storage-units"
                  fields={[
                    field("code"),
                    select("storageType", [
                      "GENERAL",
                      "REFRIGERATED",
                      "FROZEN",
                      "VENTILATED",
                    ]),
                    decimal("capacityKg"),
                    decimal("minimumCelsius"),
                    decimal("maximumCelsius"),
                    field("hasAirflow", { type: "boolean" }),
                  ]}
                  fixed={{ warehouseId: warehouse, active: true }}
                  initial={{ active: true }}
                />
                <Advanced title="Edit active storage units">
                  {(summary.units as Entity[]).map((unit) => (
                    <ActionForm
                      key={String(unit.id)}
                      title={t("Edit") + " " + unit.name}
                      method="PUT"
                      path={"/storage-units/" + unit.id}
                      fields={[
                        field("code"),
                        select("storageType", [
                          "GENERAL",
                          "REFRIGERATED",
                          "FROZEN",
                          "VENTILATED",
                        ]),
                        decimal("capacityKg"),
                        decimal("minimumCelsius"),
                        decimal("maximumCelsius"),
                        field("hasAirflow", { type: "boolean" }),
                      ]}
                      fixed={{ warehouseId: warehouse, active: true }}
                      initial={{ ...unit, code: unit.name }}
                    />
                  ))}
                  <p>
                    {t(
                      "An administrator handles unit deactivation. Referenced environmental definitions cannot be changed.",
                    )}
                  </p>
                </Advanced>
                <div className="actions">
                  <TextLink to="/units">
                    {t("Storage units and rates")}
                  </TextLink>
                  <TextLink to="/requests?status=SUBMITTED">
                    {t("Customer requests")}
                  </TextLink>
                  <TextLink to="/inventory">
                    {t("Customer storage and operations")}
                  </TextLink>
                  <TextLink to="/billing">{t("Billing & Payments")}</TextLink>
                  <TextLink to="/quality">
                    {t("Check Product Condition")}
                  </TextLink>
                </div>
              </Card>
              <CarePanel type="BUSINESS" id={warehouse} />
            </>
          )}
        </>
      )}
      <AlertsPanel />
    </>
  );
}
export function AlertsPanel() {
  const { t } = useLocale();
  const command = useCommand();
  const [alerts, setAlerts] = useState<Entity[]>();
  return (
    <Card title="Review recorded alerts">
      <p>
        {t(
          "Evaluates up to 100 owned batches when requested. No monitoring runs while the local app is stopped. Previous alerts are retained as history.",
        )}
      </p>
      <Button
        disabled={command.pending}
        onClick={async () => {
          const result = await command.run<Entity[]>("/v3/alerts/evaluate", {});
          if (result) setAlerts(result);
        }}
      >
        {t("Check for updates")}
      </Button>
      <ErrorPanel error={command.error} />
      {alerts && (
        <DataTable
          data={alerts}
          columns={["message", "created_at"].map((key) => ({ key }))}
        />
      )}
    </Card>
  );
}
export function StorageChoicePage() {
  const { t } = useLocale();
  const validation = useLocalizedValidation();
  const locations = useApi<Entity[]>("/v3/locations");
  const [input, setInput] = useState<Entity>({ days: "7" });
  const command = useCommand();
  const [result, setResult] = useState<Entity>();
  return (
    <>
      <PageHeading
        title="Compare storage options"
        description="Use known expenses, recorded rates and configured conditions. Unknown values remain explicit."
      />
      <form
        {...validation}
        onSubmit={async (e) => {
          e.preventDefault();
          const response = await command.run<Entity>(
            "/v3/storage-comparison",
            payload(
              [
                reference("productId", "/products"),
                field("locationId"),
                reference("unitId", "/storage-units"),
                decimal("quantityKg"),
                field("days"),
                decimal("personalTransportBdt", { required: false }),
                decimal("warehouseTransportBdt", { required: false }),
              ],
              input,
            ),
          );
          if (response) setResult(response);
        }}
      >
        <Card title="Choose storage to compare">
          <Choice
            required
            label="Product"
            path="/products"
            value={String(input.productId || "")}
            onChange={(id) => setInput({ ...input, productId: id })}
          />
          <label>
            {t("My Storage Locations")}
            <select
              required
              value={String(input.locationId || "")}
              onChange={(e) =>
                setInput({ ...input, locationId: e.target.value })
              }
            >
              <option value="">{t("Choose")}</option>
              {locations.data?.map((row) => (
                <option key={String(row.id)} value={String(row.id)}>
                  {String(row.name)}
                </option>
              ))}
            </select>
          </label>
          <Choice
            required
            label="Registered storage unit"
            path="/storage-units"
            value={String(input.unitId || "")}
            onChange={(id) => setInput({ ...input, unitId: id })}
          />
          <Fields
            fields={[
              decimal("quantityKg"),
              field("days", { label: "Expected days" }),
              decimal("personalTransportBdt", { required: false }),
              decimal("warehouseTransportBdt", { required: false }),
            ]}
            value={input}
            setValue={setInput}
          />
          <ErrorPanel error={command.error || locations.error} />
          <Button disabled={command.pending}>{t("Compare storage")}</Button>
        </Card>
      </form>
      {result && (
        <Card title="Storage comparison">
          <Details data={result} />
          <CarePanel
            type="STORAGE_COMPARISON"
            id={String(result.projectionId)}
          />
        </Card>
      )}
      <TextLink to="/add-products">{t("Add Products")}</TextLink>
    </>
  );
}
