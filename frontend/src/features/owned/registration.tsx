import { useState } from "react";
import { useNavigate, Link } from "react-router-dom";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { useSession } from "@/features/auth/session";
import { useLocalizedValidation } from "@/hooks/validation";
import {
  Fields,
  ActionForm,
  field,
  decimal,
  select,
  payload,
  reference,
} from "@/components/forms";
import {
  PageHeading,
  Card,
  Details,
  ErrorPanel,
  Badge,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { Choice } from "@/features/workspace/customer";
import { Steps, useCommand, TextLink } from "@/features/workspace/shared";
import { today, amount } from "@/utils/format";
import type { Entity } from "@/types/api";
import { useOwnedWorkspace, GuideView } from "./shared";
export const locationFields = [
  field("name", { label: "Storage name" }),
  select("storageType", ["HOME", "STOREROOM", "FARM", "OTHER"]),
  field("description", { label: "Location description", required: false }),
  select("environment", [
    "NORMAL_ROOM",
    "DRY",
    "VENTILATED",
    "REFRIGERATED",
    "COLD",
    "OTHER",
    "UNKNOWN",
  ]),
  decimal("capacityKg", { label: "Capacity (kg), if known", required: false }),
  decimal("temperatureCelsius", { required: false }),
  decimal("humidityPercent", { required: false }),
  select("ventilation", ["YES", "NO", "UNKNOWN"]),
  decimal("dailyExpenseBdt", {
    label: "Known daily location expense (BDT)",
    required: false,
  }),
  field("active", { type: "boolean" }),
];
export function LocationsPage() {
  const { t } = useLocale();
  const locations = useApi<Entity[]>("/v3/locations");
  return (
    <>
      <PageHeading
        title="My Storage Locations"
        description="Unknown measurements stay unknown. Deactivate a location only after its inventory is resolved."
        action={
          <ActionForm
            title="Add storage location"
            path="/v3/locations"
            fields={locationFields}
            initial={{
              storageType: "HOME",
              environment: "UNKNOWN",
              ventilation: "UNKNOWN",
              active: true,
            }}
          />
        }
      />
      <ErrorPanel error={locations.error} />
      <div className="product-grid">
        {locations.data?.map((row) => (
          <Card key={String(row.id)} title={String(row.name)}>
            <Badge value={row.environment} />
            <Details
              data={{
                description: row.description,
                capacityKg: row.capacityKg,
                temperatureCelsius: row.temperatureCelsius,
                humidityPercent: row.humidityPercent,
                ventilation: row.ventilation,
                dailyExpenseBdt: row.dailyExpenseBdt,
              }}
            />
            <ActionForm
              title="Edit storage location"
              method="PUT"
              path={"/v3/locations/" + row.id}
              fields={locationFields}
              initial={{
                ...row,
                storageType: row.storage_type,
                active: row.active === 1,
              }}
            />
          </Card>
        ))}
      </div>
      <TextLink to="/add-products">{t("Add Products")}</TextLink>
    </>
  );
}
const originFields = [
  select("origin", ["OWN_HARVEST", "PURCHASED", "OTHER"]),
  field("variety", { label: "Variety, if known", required: false }),
];
const costFields = [
  select("condition", [
    "NORMAL",
    "COLOR_CHANGED",
    "UNUSUAL_SMELL",
    "VISIBLE_DAMAGE",
    "PESTS",
    "SPOILAGE",
    "EXCESS_MOISTURE",
    "UNKNOWN",
  ]),
  field("packaging", { required: false }),
  decimal("acquisitionBdt", {
    label: "Acquisition or production cost (BDT)",
    required: false,
  }),
  decimal("transportBdt", { required: false }),
  decimal("handlingBdt", { required: false }),
  field("costsComplete", {
    label: "All applicable acquisition and storage expenses recorded",
    type: "boolean",
    required: false,
  }),
];
export function AddProductPage() {
  const { t, language } = useLocale();
  const { user } = useSession();
  const validation = useLocalizedValidation();
  const command = useCommand(),
    care = useCommand();
  const locations = useApi<Entity[]>("/v3/locations");
  const workspace = useOwnedWorkspace();
  const [step, setStep] = useState(0),
    [context, setContext] = useState("PERSONAL");
  const [data, setData] = useState<Entity>({
    origin: "OWN_HARVEST",
    storedOn: today(),
    condition: "UNKNOWN",
    costsComplete: false,
  });
  const [result, setResult] = useState<Entity>();
  const [tips, setTips] = useState<Entity>();
  const [optIn, setOptIn] = useState(false);
  const [message, setMessage] = useState("");
  const fields = [
    reference("productId", "/products"),
    ...originFields,
    decimal("quantityKg"),
    field("originOn", {
      type: "date",
      required: data.origin !== "OTHER",
      max: today(),
    }),
    field("storedOn", { type: "date", max: today() }),
    ...costFields,
  ];
  const units = useApi<Entity[]>(
    "/v3/owned-units",
    context === "OWN_COMMERCIAL",
  );
  return (
    <>
      <PageHeading
        title="Add Products"
        description="Choose your products and storage. Personal registration is immediate; a third-party request still needs receiving and approval."
      />
      <Steps
        current={result ? 6 : step}
        labels={[
          "Choose product",
          "Product origin",
          "Quantity & dates",
          "Choose storage",
          "Condition & costs",
          "Review",
          "Saved",
        ]}
      />
      {result ? (
        <Card
          title={
            context === "THIRD_PARTY"
              ? "Your storage request has been submitted"
              : "Your product is registered"
          }
        >
          <p>
            {t(
              context === "THIRD_PARTY"
                ? "This is a request, not physical stored inventory."
                : "Your owned stock and its opening movement are recorded.",
            )}
          </p>
          <TextLink
            to={
              context === "THIRD_PARTY"
                ? "/my-requests?record=" + result.id
                : "/owned/" + result.id
            }
          >
            {t("View product and next steps")}
          </TextLink>
          {care.pending && (
            <p role="status">{t("Generating care guidance…")}</p>
          )}
          <ErrorPanel error={care.error} />
          {tips && <GuideView data={tips} />}
        </Card>
      ) : (
        <form
          {...validation}
          className="storage-wizard"
          onSubmit={async (event) => {
            event.preventDefault();
            setMessage("");
            if (step < 5) {
              setStep(step + 1);
              return;
            }
            const values = payload(fields, data);
            let path = "/v3/stocks",
              body: Entity = { ...values };
            delete body.productId;
            body.productId = data.productId;
            if (context === "THIRD_PARTY") {
              if (user!.role === "FARMER" && data.origin !== "OWN_HARVEST") {
                setMessage(
                  t(
                    "Registered farmer requests currently require own harvest. Choose personal storage for another origin.",
                  ),
                );
                return;
              }
              path = "/storage-requests";
              body = {
                productId: data.productId,
                warehouseId: data.warehouseId,
                quantityKg: data.quantityKg,
                ownProduce: user!.role === "FARMER",
                ...(user!.role === "FARMER"
                  ? { harvestOn: data.originOn }
                  : { supplierLotReference: data.supplierLotReference }),
                notes: "Owner-reported condition: " + data.condition,
              };
            } else {
              body[context === "PERSONAL" ? "locationId" : "unitId"] =
                data[context === "PERSONAL" ? "locationId" : "unitId"];
            }
            const saved = await command.run<Entity>(path, body);
            if (saved) {
              setResult(saved);
              if (optIn && context !== "THIRD_PARTY") {
                const guide = await care.run<Entity>(
                  "/v3/guidance/OWNED/" + saved.id,
                  { language, purpose: "CARE" },
                );
                if (guide) setTips(guide);
              }
            }
          }}
        >
          <Card
            title={
              [
                "Choose an agricultural product",
                "Where did this product come from?",
                "Quantity and relevant dates",
                "Where will you store it?",
                "Known condition and expenses",
                "Review your product",
              ][step]
            }
          >
            {step === 0 && (
              <Choice
                required
                label="Product"
                path="/products"
                value={String(data.productId || "")}
                onChange={(id) => setData({ ...data, productId: id })}
              />
            )}{" "}
            {step === 1 && (
              <Fields fields={originFields} value={data} setValue={setData} />
            )}{" "}
            {step === 2 && (
              <Fields
                fields={[
                  decimal("quantityKg", { label: "Quantity (kg)" }),
                  field("originOn", {
                    label:
                      data.origin === "PURCHASED"
                        ? "Purchase date"
                        : "Harvest or origin date",
                    type: "date",
                    required: data.origin !== "OTHER",
                    max: today(),
                  }),
                  field("storedOn", {
                    label: "Storage start date",
                    type: "date",
                    max: today(),
                  }),
                ]}
                value={data}
                setValue={setData}
              />
            )}{" "}
            {step === 3 && (
              <>
                <fieldset className="path-options">
                  <legend>{t("Storage context")}</legend>
                  {[
                    ["PERSONAL", "My personal storage"],
                    ["OWN_COMMERCIAL", "My commercial warehouse"],
                    ["THIRD_PARTY", "Registered third-party warehouse"],
                  ]
                    .filter(
                      ([key]) =>
                        key !== "OWN_COMMERCIAL" ||
                        workspace.data?.warehouses.length,
                    )
                    .map(([key, label]) => (
                      <label key={key}>
                        <input
                          type="radio"
                          name="storageContext"
                          value={key}
                          checked={context === key}
                          onChange={() => setContext(key)}
                        />
                        {t(label)}
                      </label>
                    ))}
                </fieldset>
                {context === "PERSONAL" ? (
                  <>
                    <label>
                      {t("My Storage Locations")}
                      <select
                        aria-label={t("My Storage Locations")}
                        required
                        value={String(data.locationId || "")}
                        onChange={(e) =>
                          setData({ ...data, locationId: e.target.value })
                        }
                      >
                        <option value="">{t("Choose")}</option>
                        {locations.data
                          ?.filter((row) => row.active === 1)
                          .map((row) => (
                            <option key={String(row.id)} value={String(row.id)}>
                              {String(row.name)} · {t(String(row.environment))}
                            </option>
                          ))}
                      </select>
                    </label>
                    <ActionForm
                      title="Add storage location"
                      path="/v3/locations"
                      fields={locationFields}
                      initial={{
                        storageType: "HOME",
                        environment: "UNKNOWN",
                        ventilation: "UNKNOWN",
                        active: true,
                      }}
                    />
                  </>
                ) : context === "OWN_COMMERCIAL" ? (
                  <label>
                    {t("Storage room")}
                    <select
                      required
                      value={String(data.unitId || "")}
                      onChange={(e) =>
                        setData({ ...data, unitId: e.target.value })
                      }
                    >
                      <option value="">{t("Choose")}</option>
                      {units.data?.map((row) => (
                        <option key={String(row.id)} value={String(row.id)}>
                          {String(row.name)} · {amount(row.availableKg, "kg")}
                        </option>
                      ))}
                    </select>
                  </label>
                ) : (
                  <>
                    <Choice
                      required
                      label="Warehouse"
                      path="/warehouses"
                      value={String(data.warehouseId || "")}
                      onChange={(id) => setData({ ...data, warehouseId: id })}
                    />
                    {user!.role === "TRADER" && (
                      <Fields
                        fields={[
                          field("supplierLotReference", {
                            label: "Supplier or lot reference",
                          }),
                        ]}
                        value={data}
                        setValue={setData}
                      />
                    )}
                    <p className="notice">
                      {t(
                        "This submits a warehouse request. No physical inventory is created until receiving and deposit.",
                      )}
                    </p>
                  </>
                )}
                <ErrorPanel error={locations.error || units.error} />
                <Link className="text-link" to="/storage-choice">
                  {t("Compare personal storage and warehouse")}
                </Link>
              </>
            )}{" "}
            {step === 4 && (
              <>
                <Fields fields={costFields} value={data} setValue={setData} />
                <p className="notice">
                  {t(
                    "Leave unknown costs empty. Profit stays incomplete until applicable expenses are explicitly recorded. Enter zero only when no expense applies.",
                  )}
                </p>
              </>
            )}{" "}
            {step === 5 && (
              <>
                <Details
                  data={{
                    productId: data.productId,
                    origin: data.origin,
                    quantityKg: data.quantityKg,
                    originOn: data.originOn,
                    storedOn: data.storedOn,
                    storageContext: context,
                    condition: data.condition,
                    acquisitionBdt: data.acquisitionBdt,
                    transportBdt: data.transportBdt,
                    handlingBdt: data.handlingBdt,
                  }}
                />
                <p className="notice">
                  {t(
                    context === "THIRD_PARTY"
                      ? "Submitting requests does not confirm physical storage."
                      : "This immediately registers your own inventory and opening stock movement.",
                  )}
                </p>
                {context !== "THIRD_PARTY" && (
                  <label className="checkbox-line">
                    <input
                      type="checkbox"
                      checked={optIn}
                      onChange={(e) => setOptIn(e.target.checked)}
                    />
                    {t(
                      "Generate initial AI care guidance using my configured key",
                    )}
                  </label>
                )}
              </>
            )}
            <ErrorPanel error={command.error} />
            {message && <p role="alert">{message}</p>}
            <div className="actions">
              <Button
                type="button"
                variant="ghost"
                disabled={!step || command.pending}
                onClick={() => setStep(step - 1)}
              >
                {t("Back")}
              </Button>
              <Button
                disabled={command.pending || (step === 0 && !data.productId)}
              >
                {t(
                  command.pending
                    ? "Saving…"
                    : step === 5
                      ? "Confirm product"
                      : "Continue",
                )}
              </Button>
            </div>
          </Card>
        </form>
      )}
    </>
  );
}
