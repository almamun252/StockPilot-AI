import {ProductImage} from "@/features/v7/ProductImage";
import { useLocale } from "@/i18n/provider";
import { displayName } from "@/features/v5/names";
import { useState } from "react";
import { useSession } from "@/features/auth/session";
import { ResourcePage, QueryCard } from "@/components/resources";
import {
  ActionForm,
  field,
  decimal,
  reference,
  select,
  Reference,
  storageTypes,
} from "@/components/forms";
import { Card } from "@/components/common";
import type { Entity } from "@/types/api";
const category = [
  field("nameEn", { label: "English name" }),
  field("nameBn", { required: false, label: "Bangla name" }),
  field("description", { type: "textarea", required: false }),
  field("active", { type: "boolean", initial: true }),
];
const product = [
  field("nameEn", { label: "English name" }),
  field("nameBn", { required: false, label: "Bangla name" }),
  reference("categoryId", "/product-categories"),
  field("description", { type: "textarea", required: false }),
  select("measurementUnit", ["KG"], { initial: "KG" }),
  field("shelfLifeDays", { type: "integer", min: 1 }),
  decimal("minimumCelsius"),
  decimal("maximumCelsius"),
  field("requiresAirflow", { type: "boolean" }),
  field("allowedStorageTypes", { type: "multi", options: storageTypes }),
  field("active", { type: "boolean", initial: true }),
];
const warehouse = [
  reference("operatorId", "/users", {
    hint: "Choose an existing warehouse operator/manager account. Ownership does not grant customer-stock access.",
  }),
  field("name"),
  field("location"),
  field("description", { type: "textarea", required: false }),
  field("active", { type: "boolean", initial: true }),
];
const unit = [
  field("code"),
  select("storageType", storageTypes),
  decimal("capacityKg"),
  reference("warehouseId", "/warehouses", { required: false }),
  decimal("minimumCelsius"),
  decimal("maximumCelsius"),
  field("hasAirflow", { type: "boolean" }),
  field("active", { type: "boolean", initial: true }),
];
function Status({ path, r }: { path: string; r: Entity }) {
  return (
    <ActionForm
      title={r.active ? "Deactivate" : "Activate"}
      path={`${path}/${r.id}/status`}
      fixed={{ active: !r.active }}
      confirmation="Confirm the operational status change. Occupancy/history restrictions are enforced by the server."
    />
  );
}
function WarehouseDetail({ r }: { r: Entity }) {
  const { user } = useSession();
  const [person, setPerson] = useState("");
  return (
    <>
      <QueryCard
        title="Configured units"
        path={`/warehouses/${r.id}/storage-units`}
      />
      {user?.role === "SYSTEM_ADMIN" && (
        <Card title="Operational assignments">
          <ActionForm
            title="Assign operator"
            path={`/warehouses/${r.id}/assignments`}
            fields={[
              reference("userId", "/users", {
                hint: "Only active staff/managers can be assigned.",
              }),
            ]}
          />
          <label>
            Revoke existing assignment
            <Reference path="/users" value={person} onChange={setPerson} />
          </label>
          {person && (
            <ActionForm
              title="Revoke assignment"
              method="DELETE"
              path={`/warehouses/${r.id}/assignments/${person}`}
              omitBody
            />
          )}
        </Card>
      )}
    </>
  );
}
function UnitDetail({ r }: { r: Entity }) {
  const { user } = useSession();
  const [product, setProduct] = useState("");
  return (
    <>
      <p className="notice">
        COLD is the Java frozen-storage mode. Temperature settings classify
        equipment; they are not agricultural safety guidance.
      </p>
      <QueryCard
        title="Rate history"
        path={`/storage-units/${r.id}/rates`}
        table
      />
      <QueryCard
        title="Current applicable rate"
        path={`/storage-units/${r.id}/rates/current`}
      />
      {user?.role === "WAREHOUSE_MANAGER" && (
        <ActionForm
          title="Create storage rate"
          path={`/storage-units/${r.id}/rates`}
          fields={[
            field("effectiveFrom", { type: "instant" }),
            select("period", ["DAILY", "MONTHLY_30_DAY"]),
            decimal("baseRate"),
            decimal("energyRate"),
            decimal("ventilationRate"),
          ]}
        />
      )}
      <Card title="Product compatibility">
        <Reference path="/products" value={product} onChange={setProduct} />
        {product && (
          <QueryCard
            title="Compatibility result"
            path={`/storage-units/${r.id}/compatibility?productId=${encodeURIComponent(product)}`}
          />
        )}
      </Card>
      {user?.role === "SYSTEM_ADMIN" && (
        <ActionForm
          title="Assign or detach unit"
          path={`/storage-units/${r.id}/assignment`}
          fields={[
            reference("warehouseId", "/warehouses", {
              required: false,
              hint: "Leave empty only to detach an empty unit.",
            }),
          ]}
        />
      )}
    </>
  );
}
export function CatalogPage({
  kind,
}: {
  kind: "products" | "categories" | "warehouses" | "units";
}) {
  const { user } = useSession();
  const admin = user?.role === "SYSTEM_ADMIN";
  const { language } = useLocale();
  const config = {
    products: {
      title: "Products",
      path: "/v5/catalog/products",
      fields: product,
      columns: [
        "name",
        "measurementUnit",
        "shelfLifeDays",
        "allowedStorageTypes",
        "active",
      ],
    },
    categories: {
      title: "Categories",
      path: "/v5/catalog/product-categories",
      fields: category,
      columns: ["name", "description", "active"],
    },
    warehouses: {
      title: "Warehouses",
      path: "/warehouses",
      fields: warehouse,
      columns: [
        "name",
        "location",
        "capacityKg",
        "occupiedCapacityKg",
        "availableCapacityKg",
        "active",
      ],
    },
    units: {
      title: "Storage units",
      path: "/storage-units",
      fields: unit,
      columns: [
        "code",
        "storageType",
        "capacityKg",
        "occupiedCapacityKg",
        "availableCapacityKg",
        "active",
      ],
    },
  }[kind];
  return (
    <ResourcePage
      title={config.title}
      description={
        kind === "warehouses"
          ? "Storage infrastructure, configured capacity and available space."
          : "Configured definitions and operational state. Historical rules remain server controlled."
      }
      path={config.path}
      columns={config.columns.map((key) => ({
        key,
        ...(key === "name" && (kind === "products" || kind === "categories")
          ? { render: (row: Entity) => displayName(row, language) }
          : {}),
      }))}
      fields={config.fields}
      canCreate={admin}
      canEdit={admin}
      filters={[
        ...(admin ? [{ name: "active", options: ["true", "false"] }] : []),
        ...(kind === "units"
          ? [{ name: "storageType", options: storageTypes }]
          : []),
      ]}
      detail={(r) => (
        <>
          {kind === "products" && <ProductImage productId={r.id} className="v7-advice-image"/>}
          {admin && (
            <Status path={config.path.replace("/v5/catalog", "")} r={r} />
          )}{" "}
          {kind === "warehouses" && <WarehouseDetail r={r} />}{" "}
          {kind === "units" && <UnitDetail r={r} />}
        </>
      )}
    />
  );
}
export function UsersPage() {
  const marketAdmin = useSession().user?.role === "MARKET_ADMIN";
  const {t} = useLocale();
  const roles = marketAdmin
    ? ["MARKET_REPRESENTATIVE"]
    : [
        "SYSTEM_ADMIN",
        "MARKET_ADMIN",
        "WAREHOUSE_MANAGER",
        "WAREHOUSE_STAFF",
        "MARKET_REPRESENTATIVE",
      ];
  return (
    <ResourcePage
      title={marketAdmin ? "Manage Representatives" : "Users"}
      description={marketAdmin ? "Create representatives and manage their access. Assign markets from Market assignments." : "Approve pending customers and maintain active operational accounts. Existing roles cannot be reassigned through the current API."}
      path="/users"
      canCreate
      fields={[
        field("email", { type: "email" }),
        field("password", { type: "password" }),
        field("displayName"),
        select("role", roles),
      ]}
      filters={[
        { name: "status", options: ["PENDING", "ACTIVE", "SUSPENDED"] },
        {
          name: "role",
          options: marketAdmin ? roles : [...roles, "FARMER", "TRADER"],
        },
      ]}
      columns={["displayName", "email", "role", "status"].map((key) => ({
        key, ...(key === "role" ? {render:(r:Entity)=>t(String(r.role))} : {}),
      }))}
      detail={(r) => (
        <div className="actions">
          <ActionForm
            title="Change account status"
            path={`/users/${r.id}/status`}
            fields={[
              select("status", ["ACTIVE", "SUSPENDED"]),
              field("reason"),
            ]}
            confirmation="This changes access and revokes old sessions. Your own administrator status cannot be changed here."
          />
          <ActionForm
            title="Edit profile"
            method="PATCH"
            path={`/users/${r.id}`}
            initial={r}
            fields={[
              field("displayName"),
              field("phone", { required: false }),
              field("address", { required: false }),
            ]}
          />
        </div>
      )}
    />
  );
}
