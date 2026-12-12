import { useLocalizedValidation } from "@/hooks/validation";
import { useState } from "react";
import { useSession, customer } from "@/features/auth/session";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { Card, ErrorPanel, PageHeading } from "@/components/common";
import { Button } from "@/components/ui/button";
import { ActionForm, field, select } from "@/components/forms";
import { useCommand, Advanced, TextLink } from "@/features/workspace/shared";
import { amount, today } from "@/utils/format";
import type { Entity } from "@/types/api";
import { useCatalog, Field } from "./shared";
export function AddV4() {
  const validation = useLocalizedValidation();
  const { t } = useLocale(),
    { user } = useSession(),
    catalog = useCatalog();
  const locations = useApi<Entity[]>("/v3/locations"),
    units = useApi<Entity[]>("/v3/owned-units");
  const command = useCommand(),
    costCommand = useCommand();
  const [product, setProduct] = useState(""),
    [search, setSearch] = useState(""),
    [quantity, setQuantity] = useState(""),
    [cost, setCost] = useState(""),
    [costMode, setCostMode] = useState("TOTAL"),
    [costPreview, setPreview] = useState<Entity>(),
    [context, setContext] = useState("PERSONAL"),
    [place, setPlace] = useState(""),
    [stored, setStored] = useState(today()),
    [origin, setOrigin] = useState("OTHER"),
    [originOn, setOriginOn] = useState(""),
    [transport, setTransport] = useState(""),
    [handling, setHandling] = useState(""),
    [variety, setVariety] = useState(""),
    [packaging, setPackaging] = useState(""),
    [condition, setCondition] = useState("UNKNOWN"),
    [complete, setComplete] = useState(false),
    [lot, setLot] = useState(""),
    [result, setResult] = useState<Entity>(),
    [message, setMessage] = useState("");
  const places =
    context === "PERSONAL"
      ? locations.data || []
      : context === "COMMERCIAL"
        ? units.data || []
        : catalog.warehouses;
  const options = catalog.products.filter(
    (p) =>
      p.active !== false &&
      (String(p.name) + " " + t(String(p.name)))
        .toLocaleLowerCase()
        .includes(search.toLocaleLowerCase()),
  );
  if (result)
    return (
      <Card
        title={
          context === "THIRD_PARTY"
            ? "Storage request submitted"
            : "Product added"
        }
      >
        <p role="status">
          {t(
            context === "THIRD_PARTY"
              ? "The warehouse will inspect and receive your products. Storage is not yet confirmed."
              : "Your product is saved. You can get advice or record a sale when ready.",
          )}
        </p>
        <div className="actions">
          <TextLink
            to={
              context === "THIRD_PARTY"
                ? "/my-requests?record=" + result.id
                : "/product/OWNED/" + result.id
            }
          >
            {t("View Product")}
          </TextLink>
          {context !== "THIRD_PARTY" && (
            <TextLink to={"/advice?context=OWNED&stock=" + result.id}>
              {t("Get Care Advice")}
            </TextLink>
          )}
          <TextLink to="/">{t("Return Home")}</TextLink>
        </div>
      </Card>
    );
  return (
    <>
      <PageHeading
        title="Add Products"
        description="A few details are enough to get started."
      />
      <form
        {...validation}
        className="v4-registration"
        onSubmit={async (e) => {
          if (e.target !== e.currentTarget) return;
          e.preventDefault();
          setMessage("");
          if (costMode === "PER_KG" && cost && !costPreview) {
            setMessage(t("Calculate the total cost before saving."));
            return;
          }
          const acquisition = cost
            ? costMode === "PER_KG"
              ? costPreview?.totalBdt
              : cost
            : null;
          const body =
            context === "THIRD_PARTY"
              ? {
                  productId: product,
                  warehouseId: place,
                  quantityKg: quantity,
                  ownProduce: user!.role === "FARMER",
                  ...(user!.role === "FARMER"
                    ? { harvestOn: originOn }
                    : { supplierLotReference: lot }),
                  notes: "",
                }
              : {
                  productId: product,
                  [context === "PERSONAL" ? "locationId" : "unitId"]: place,
                  quantityKg: quantity,
                  acquisitionBdt: acquisition,
                  transportBdt: transport || null,
                  handlingBdt: handling || null,
                  costsComplete: complete,
                  origin,
                  originOn: originOn || null,
                  storedOn: stored,
                  variety: variety || null,
                  packaging: packaging || null,
                  condition,
                };
          const saved = await command.run<Entity>(
            context === "THIRD_PARTY" ? "/storage-requests" : "/v3/stocks",
            body,
          );
          if (saved) setResult(saved);
        }}
      >
        <Card title="1. Which product?">
          <Field label="Search products" value={search} onChange={setSearch} />
          <div className="v4-product-choices">
            {options.map((p) => (
              <button
                type="button"
                key={String(p.id)}
                className={
                  product === p.id ? "choice-card selected" : "choice-card"
                }
                aria-pressed={product === p.id}
                onClick={() => setProduct(String(p.id))}
              >
                <span aria-hidden>🌱</span>
                {t(String(p.name))}
              </button>
            ))}
          </div>
          <input
            aria-label={t("Selected product")}
            className="v4-required-choice"
            value={product}
            onChange={() => {}}
            required
            tabIndex={-1}
          />
        </Card>
        <Card title="2. How much?">
          <Field
            label="Quantity (kg)"
            required
            type="number"
            value={quantity}
            onChange={(value) => {
              setQuantity(value);
              setPreview(undefined);
            }}
          />
        </Card>
        <Card title="3. Production or purchase cost">
          <p>{t("Leave the cost blank if it is not known.")}</p>
          <div className="page-tabs">
            <button
              type="button"
              className={costMode === "TOTAL" ? "selected" : ""}
              onClick={() => {
                setCostMode("TOTAL");
                setCost("");
                setPreview(undefined);
              }}
            >
              {t("Total cost")}
            </button>
            <button
              type="button"
              className={costMode === "PER_KG" ? "selected" : ""}
              onClick={() => {
                setCostMode("PER_KG");
                setCost("");
                setPreview(undefined);
              }}
            >
              {t("Cost per kg")}
            </button>
          </div>
          <Field
            label={
              costMode === "TOTAL" ? "Total cost (BDT)" : "Cost per kg (BDT)"
            }
            type="number"
            step={costMode === "TOTAL" ? "0.01" : "0.000001"}
            value={cost}
            onChange={(value) => {
              setCost(value);
              setPreview(undefined);
            }}
          />
          {costMode === "PER_KG" && (
            <>
              <Button
                type="button"
                variant="secondary"
                disabled={!cost || !quantity || costCommand.pending}
                onClick={async () => {
                  const preview = await costCommand.run<Entity>(
                    "/v4/cost-preview",
                    { quantityKg: quantity, priceBdtPerKg: cost },
                  );
                  if (preview) setPreview(preview);
                }}
              >
                {t("Calculate total cost")}
              </Button>
              {costPreview && (
                <p>
                  {t("Total cost")}: {amount(costPreview.totalBdt)}
                </p>
              )}
              <ErrorPanel error={costCommand.error} />
            </>
          )}
          {context === "THIRD_PARTY" && (
            <p className="notice">
              {t(
                "The warehouse records the accepted lot cost at receiving. This request does not record an acquisition expense.",
              )}
            </p>
          )}
        </Card>
        <Card title="4. Where is it stored?">
          <div className="choice-grid">
            {[
              ["PERSONAL", "My personal storage"],
              ["COMMERCIAL", "My commercial warehouse"],
              ["THIRD_PARTY", "Registered third-party warehouse"],
            ]
              .filter(
                ([key]) =>
                  key !== "COMMERCIAL" || (units.data?.length || 0) > 0,
              )
              .filter(([key]) => key !== "THIRD_PARTY" || customer(user!.role))
              .map(([key, label]) => (
                <Button
                  type="button"
                  key={key}
                  variant={context === key ? "default" : "secondary"}
                  onClick={() => {
                    setContext(key);
                    setPlace("");
                  }}
                >
                  {t(label)}
                </Button>
              ))}
          </div>
          <p>
            {t(
              context === "THIRD_PARTY"
                ? "The warehouse must approve, inspect and receive your products."
                : context === "COMMERCIAL"
                  ? "Your warehouse capacity and product compatibility will be checked."
                  : "Save directly in your personal storage. No warehouse approval is needed.",
            )}
          </p>
          <div className="choice-grid">
            {places
              .filter((p) => p.active !== false && p.active !== 0)
              .map((p) => (
                <label
                  className={
                    place === p.id ? "choice-card selected" : "choice-card"
                  }
                  key={String(p.id)}
                >
                  <input
                    type="radio"
                    name="storage"
                    value={String(p.id)}
                    required
                    checked={place === p.id}
                    onChange={() => setPlace(String(p.id))}
                  />
                  {String(p.name || p.code)}
                </label>
              ))}
          </div>
          {context === "PERSONAL" && (
            <ActionForm
              title="Add storage location"
              path="/v3/locations"
              fields={[
                field("name", { label: "Storage name" }),
                select("storageType", ["HOME", "STOREROOM", "FARM", "OTHER"]),
                select("environment", [
                  "UNKNOWN",
                  "DRY",
                  "VENTILATED",
                  "NORMAL_ROOM",
                  "REFRIGERATED",
                  "COLD",
                  "OTHER",
                ]),
                select("ventilation", ["UNKNOWN", "YES", "NO"]),
                field("active", { type: "boolean" }),
              ]}
              initial={{
                storageType: "HOME",
                environment: "UNKNOWN",
                ventilation: "UNKNOWN",
                active: true,
              }}
            />
          )}
        </Card>
        <Card title="5. When did storage begin?">
          {context !== "THIRD_PARTY" ? (
            <Field
              label="Storage start date"
              required
              type="date"
              value={stored}
              onChange={setStored}
            />
          ) : (
            <p>
              {t(
                "The warehouse records the storage start when it receives your products.",
              )}
            </p>
          )}
          {context === "THIRD_PARTY" &&
            (user!.role === "FARMER" ? (
              <Field
                label="Harvest date"
                required
                type="date"
                value={originOn}
                onChange={setOriginOn}
              />
            ) : (
              <Field
                label="Supplier or lot reference"
                required
                value={lot}
                onChange={setLot}
              />
            ))}
        </Card>
        <Advanced title="Additional information">
          <label className="field">
            {t("Product origin")}
            <select value={origin} onChange={(e) => setOrigin(e.target.value)}>
              {["OTHER", "OWN_HARVEST", "PURCHASED"].map((o) => (
                <option key={o} value={o}>
                  {t(o)}
                </option>
              ))}
            </select>
          </label>
          <Field
            label="Harvest or purchase date"
            type="date"
            required={context !== "THIRD_PARTY" && origin !== "OTHER"}
            value={originOn}
            onChange={setOriginOn}
          />
          <Field
            label="Variety, if known"
            value={variety}
            onChange={setVariety}
          />
          <Field label="Packaging" value={packaging} onChange={setPackaging} />
          <Field
            label="Transport cost (BDT)"
            type="number"
            step="0.01"
            value={transport}
            onChange={setTransport}
          />
          <Field
            label="Handling cost (BDT)"
            type="number"
            step="0.01"
            value={handling}
            onChange={setHandling}
          />
          <label className="field">
            {t("Product Condition")}
            <select
              value={condition}
              onChange={(e) => setCondition(e.target.value)}
            >
              {[
                "UNKNOWN",
                "NORMAL",
                "COLOR_CHANGED",
                "UNUSUAL_SMELL",
                "VISIBLE_DAMAGE",
                "PESTS",
                "SPOILAGE",
                "EXCESS_MOISTURE",
              ].map((o) => (
                <option key={o} value={o}>
                  {t(o)}
                </option>
              ))}
            </select>
          </label>
          <label className="v4-check">
            <input
              type="checkbox"
              checked={complete}
              onChange={(e) => setComplete(e.target.checked)}
            />
            {t(
              "All applicable costs are recorded, including explicit zero expenses",
            )}
          </label>
          <p>{t("Blank costs and measurements remain unknown.")}</p>
        </Advanced>
        <ErrorPanel error={command.error || locations.error || units.error} />
        {message && <p role="alert">{message}</p>}
        <Button type="submit" disabled={command.pending || !product || !place}>
          {t(
            command.pending
              ? "Saving…"
              : context === "THIRD_PARTY"
                ? "Submit storage request"
                : "Save Product",
          )}
        </Button>
      </form>
    </>
  );
}
