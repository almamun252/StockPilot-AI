import { ProductPicker } from "@/features/v7/ProductPicker";
import { ProductImage } from "@/features/v7/ProductImage";
import { Steps } from "@/features/workspace/shared";
import { focusField, useLocalizedValidation } from "@/hooks/validation";
import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useNavigate } from "react-router-dom";
import { api, params } from "@/api/client";
import { feedback, fieldMessage } from "@/api/feedback";
import { useSession, customer } from "@/features/auth/session";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { Card, ErrorPanel, PageHeading } from "@/components/common";
import { Button } from "@/components/ui/button";
import { ActionForm, field, select } from "@/components/forms";
import { useCommand, Advanced, TextLink } from "@/features/workspace/shared";
import { amount, date, today } from "@/utils/format";
import type { Entity } from "@/types/api";
import { useCatalog, Field } from "./shared";
export function AddV4() {
  const validation = useLocalizedValidation();
  const navigate = useNavigate();
  const { t } = useLocale(),
    { user } = useSession(),
    catalog = useCatalog();
  const locations = useApi<Entity[]>("/v3/locations"),
    units = useApi<Entity[]>("/v3/owned-units");
  const command = useCommand();
  const [step, setStep] = useState(0),
    [review, setReview] = useState(false),
    [product, setProduct] = useState(""),
    [quantity, setQuantity] = useState(""),
    [cost, setCost] = useState(""),
    [complete, setComplete] = useState(false),
    [costMode, setCostMode] = useState("TOTAL"),
    [previewKey, setPreviewKey] = useState(""),
    [costErrors, setCostErrors] = useState<Record<string, string>>({}),
    [focusName, setFocusName] = useState(""),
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
    [lot, setLot] = useState(""),
    [result, setResult] = useState<Entity>(),
    [message, setMessage] = useState("");
  const places =
    context === "PERSONAL"
      ? locations.data || []
      : context === "COMMERCIAL"
        ? units.data || []
        : catalog.warehouses;
  const selected = catalog.products.find((p) => p.id === product);
  const costFields = {
    acquisitionBdt: cost,
    transportBdt: transport,
    handlingBdt: handling,
  };
  const known = Object.values(costFields).some((value) => value.trim() !== "");
  const draft = known
    ? JSON.stringify({
        quantityKg: quantity,
        ...(costMode === "PER_KG"
          ? { priceBdtPerKg: cost || null }
          : { acquisitionBdt: cost || null }),
        transportBdt: transport || null,
        handlingBdt: handling || null,
      })
    : "";
  useEffect(() => {
    const timer = window.setTimeout(() => setPreviewKey(draft), 280);
    return () => window.clearTimeout(timer);
  }, [draft]);
  const preview = useQuery({
    queryKey: ["registration-cost-preview", previewKey],
    enabled:
      !!previewKey &&
      previewKey === draft &&
      Number(quantity) > 0 &&
      Object.values(costFields).every(
        (value) => !value || /^\d+(?:\.\d+)?$/.test(value),
      ),
    queryFn: ({ signal }) =>
      api<Entity>("/v4/registration-cost-preview", {
        method: "POST",
        body: JSON.parse(previewKey),
        signal,
      }),
    staleTime: 30000,
    retry: false,
  });
  const costPreview = draft === previewKey ? preview.data : undefined;
  const awaitingPreview = known && !costPreview && !preview.error;
  const incomplete = feedback(command.error).code === "INCOMPLETE_COSTS";
  useEffect(() => {
    if (!review && step === 1 && focusName) {
      focusField(document.getElementById(focusName));
      setFocusName("");
    }
  }, [review, step, focusName]);
  function changeCost(
    key: string,
    setter: (value: string) => void,
    value: string,
  ) {
    setter(value);
    command.clearError();
    setMessage("");
    setCostErrors((previous) => {
      const next = { ...previous };
      delete next[key];
      return next;
    });
  }
  function recoverCosts(continueIncomplete: boolean) {
    const fields = feedback(command.error).fields;
    const missing =
      Object.keys(fields).find((key) => key in costFields) ||
      Object.entries(costFields).find(([, value]) => value.trim() === "")?.[0];
    command.clearError();
    setMessage("");
    if (continueIncomplete) {
      setComplete(false);
      setCostErrors({});
      if (review) {
        focusField(document.getElementById("confirm-registration"));
        return;
      }
    } else {
      setCostErrors(
        Object.fromEntries(
          Object.entries(fields).map(([key, value]) => [
            key,
            fieldMessage(value),
          ]),
        ),
      );
    }
    setReview(false);
    setStep(1);
    setFocusName(missing || "acquisitionBdt");
  }
  function validateCosts() {
    const errors: Record<string, string> = {};
    if (
      !/^\d+(?:\.\d{1,3})?$/.test(quantity) ||
      Number(quantity) <= 0 ||
      Number(quantity) > 1e9
    ) {
      errors.quantityKg =
        "Enter a quantity greater than zero, with up to three decimal places.";
    }
    for (const [key, value] of Object.entries(costFields)) {
      const unit = key === "acquisitionBdt" && costMode === "PER_KG";
      const syntax = unit ? /^\d+(?:\.\d{1,6})?$/ : /^\d+(?:\.\d{1,2})?$/;
      if (
        value &&
        (!syntax.test(value) || Number(value) > (unit ? 1e6 : 1e12))
      ) {
        errors[key] = unit
          ? "Check the cost per kilogram."
          : fieldMessage("NONNEGATIVE_COST_REQUIRED");
      } else if (complete && !value) {
        errors[key] = fieldMessage("EXPLICIT_COST_REQUIRED");
      }
    }
    if (
      !errors.quantityKg &&
      !Object.keys(errors).length &&
      preview.error &&
      draft === previewKey
    ) {
      for (const [key, value] of Object.entries(
        feedback(preview.error).fields,
      )) {
        errors[key === "priceBdtPerKg" ? "acquisitionBdt" : key] =
          fieldMessage(value);
      }
    }
    setCostErrors(errors);
    const first = Object.keys(errors)[0];
    if (first) {
      setMessage(t("Check the highlighted fields"));
      setReview(false);
      setStep(1);
      setFocusName(first);
      return false;
    }
    if (known && !costPreview) {
      setMessage(
        t(
          preview.error
            ? "The cost total could not be checked. Try again."
            : "Checking the cost total…",
        ),
      );
      return false;
    }
    return true;
  }
  const advance = () => {
    if (step === 1 && !validateCosts()) return;
    const fields = document.querySelectorAll<
      HTMLInputElement | HTMLSelectElement
    >("#v7-step-" + step + " input, #v7-step-" + step + " select");
    const invalid = Array.from(fields).filter(
      (input) => !input.disabled && !input.checkValidity(),
    );
    if (invalid.length) {
      setMessage(t("Check the highlighted fields"));
      focusField(invalid[0]);
      return;
    }
    if (step === 2 && !place) {
      setMessage(t("Choose a storage location before continuing."));
      return;
    }
    setMessage("");
    if (step < 2) setStep(step + 1);
    else setReview(true);
    window.scrollTo({ top: 0, behavior: "smooth" });
  };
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
      <Steps
        labels={["Product", "Quantity and Cost", "Storage"]}
        current={step}
      />
      <form
        {...validation}
        className="v4-registration"
        onSubmit={async (e) => {
          if (e.target !== e.currentTarget) return;
          e.preventDefault();
          if (!review) {
            advance();
            return;
          }
          setMessage("");
          if (!validateCosts()) return;
          const acquisition = costPreview?.acquisitionBdt ?? null;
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
                  costsComplete:
                    complete &&
                    acquisition !== null &&
                    transport !== "" &&
                    handling !== "",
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
        <fieldset
          id="v7-step-0"
          hidden={step !== 0 || review}
          disabled={step !== 0 || review}
        >
          <ProductPicker
            products={catalog.products}
            selected={product}
            onSelect={setProduct}
          />
        </fieldset>
        <fieldset
          id="v7-step-1"
          hidden={step !== 1 || review}
          disabled={step !== 1 || review}
        >
          {selected && (
            <div className="v7-selected-product">
              <ProductImage product={selected} />
              <strong>{String(selected.name)}</strong>
              <button type="button" onClick={() => setStep(0)}>
                {t("Change product")}
              </button>
            </div>
          )}
          <Card title="Quantity">
            <Field
              id="quantityKg"
              error={costErrors.quantityKg}
              placeholder="For example, 25"
              label="Quantity (kg)"
              required
              min="0.001"
              type="number"
              value={quantity}
              onChange={(value) => {
                changeCost("quantityKg", setQuantity, value);
              }}
            />
          </Card>
          <Card title="Product costs">
            <fieldset className="cost-choice">
              <legend>
                {t("Do you know the complete cost of this product?")}
              </legend>
              <label>
                <input
                  type="radio"
                  name="cost-knowledge"
                  checked={complete}
                  onChange={() => {
                    setComplete(true);
                    setCostErrors({});
                    setMessage("");
                    command.clearError();
                  }}
                />
                {t("Yes, enter cost details.")}
              </label>
              <label>
                <input
                  type="radio"
                  name="cost-knowledge"
                  checked={!complete}
                  onChange={() => recoverCosts(true)}
                />
                {t("No, the complete cost is not known yet.")}
              </label>
            </fieldset>
            {!complete && (
              <p>
                {t(
                  "Enter any costs you know. Profit may be unavailable until the missing costs are recorded.",
                )}
              </p>
            )}
            {complete && (
              <p>
                {t(
                  "Enter 0 when there was no expense. A blank amount means it is unknown.",
                )}
              </p>
            )}
            <div
              className="page-tabs"
              role="group"
              aria-label={t("Acquisition cost entry")}
            >
              {["TOTAL", "PER_KG"].map((mode) => (
                <button
                  key={mode}
                  type="button"
                  aria-pressed={costMode === mode}
                  className={costMode === mode ? "selected" : ""}
                  onClick={() => {
                    if (mode !== costMode) {
                      setCostMode(mode);
                      changeCost("acquisitionBdt", setCost, "");
                    }
                  }}
                >
                  {t(
                    mode === "TOTAL" ? "Total acquisition cost" : "Cost per kg",
                  )}
                </button>
              ))}
            </div>
            <Field
              id="acquisitionBdt"
              label={
                costMode === "PER_KG"
                  ? "Cost per kg (BDT)"
                  : "Acquisition or production cost (BDT)"
              }
              type="number"
              step={costMode === "PER_KG" ? "0.000001" : "0.01"}
              placeholder="For example, 500"
              value={cost}
              required={complete}
              error={costErrors.acquisitionBdt}
              onChange={(value) => changeCost("acquisitionBdt", setCost, value)}
            />
            <Field
              id="transportBdt"
              label="Transport cost (BDT)"
              type="number"
              step="0.01"
              placeholder="For example, 0"
              value={transport}
              required={complete}
              error={costErrors.transportBdt}
              onChange={(value) =>
                changeCost("transportBdt", setTransport, value)
              }
            />
            <Field
              id="handlingBdt"
              label="Handling and packaging cost (BDT)"
              type="number"
              step="0.01"
              placeholder="For example, 0"
              value={handling}
              required={complete}
              error={costErrors.handlingBdt}
              onChange={(value) =>
                changeCost("handlingBdt", setHandling, value)
              }
            />
            <p aria-live="polite">
              <strong>{t(complete ? "Total cost" : "Known costs")}</strong>{" "}
              {costPreview?.totalKnownBdt != null
                ? amount(costPreview.totalKnownBdt)
                : awaitingPreview && Number(quantity) > 0
                  ? t("Checking the cost total…")
                  : t("Cost unknown")}
            </p>
            {draft === previewKey && (
              <ErrorPanel
                error={preview.error}
                retry={() => void preview.refetch()}
              />
            )}
            {complete &&
              Object.values(costFields).some((value) => value === "") &&
              Object.keys(costErrors).length > 0 && (
                <Button
                  type="button"
                  variant="secondary"
                  onClick={() => recoverCosts(true)}
                >
                  {t("Continue with incomplete cost information")}
                </Button>
              )}
          </Card>
        </fieldset>
        <fieldset
          id="v7-step-2"
          hidden={step !== 2 || review}
          disabled={step !== 2 || review}
        >
          <Card title="Storage">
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
                .filter(
                  ([key]) => key !== "THIRD_PARTY" || customer(user!.role),
                )
                .map(([key, label]) => (
                  <Button
                    type="button"
                    key={key}
                    variant={context === key ? "default" : "secondary"}
                    onClick={() => {
                      if (key === "THIRD_PARTY") {
                        navigate(
                          "/store" +
                            params({
                              product,
                              quantity,
                              harvest: originOn,
                              packaging,
                            }),
                        );
                        return;
                      }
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
          <Card title="Storage date">
            {context !== "THIRD_PARTY" ? (
              <Field
                label="Storage start date"
                max={today()}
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
              <select
                value={origin}
                onChange={(e) => setOrigin(e.target.value)}
              >
                {["OTHER", "OWN_HARVEST", "PURCHASED"].map((o) => (
                  <option key={o} value={o}>
                    {t(o)}
                  </option>
                ))}
              </select>
            </label>
            <Field
              label="Harvest or purchase date"
              max={stored || today()}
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
            <Field
              label="Packaging"
              value={packaging}
              onChange={setPackaging}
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
          </Advanced>
        </fieldset>
        {review && (
          <Card title="Review and confirm">
            <div className="v7-selected-product">
              <ProductImage product={selected} />
              <strong>{String(selected?.name || "")}</strong>
            </div>
            <dl className="v7-review">
              <dt>{t("Quantity")}</dt>
              <dd>{amount(quantity, "kg")}</dd>
              <dt>{t(complete ? "Total cost" : "Known costs")}</dt>
              <dd>
                {costPreview?.totalKnownBdt == null
                  ? t("Cost unknown")
                  : amount(costPreview.totalKnownBdt)}
              </dd>
              {!complete && (
                <>
                  <dt>{t("Cost information")}</dt>
                  <dd>{t("Complete cost is not known yet.")}</dd>
                </>
              )}
              <dt>{t("Storage")}</dt>
              <dd>
                {t(
                  context === "PERSONAL"
                    ? "Personal storage"
                    : context === "COMMERCIAL"
                      ? "Own warehouse"
                      : "Third-party warehouse",
                )}
              </dd>
              <dt>{t("Location")}</dt>
              <dd>
                {String(
                  places.find((p) => p.id === place)?.name ||
                    places.find((p) => p.id === place)?.code ||
                    "",
                )}
              </dd>
              <dt>{t("Storage date")}</dt>
              <dd>
                {context === "THIRD_PARTY"
                  ? t("Recorded at receiving")
                  : date(stored)}
              </dd>
            </dl>
            <Button
              type="button"
              variant="secondary"
              onClick={() => {
                setReview(false);
                setStep(1);
              }}
            >
              {t("Edit details")}
            </Button>
          </Card>
        )}
        <ErrorPanel
          error={command.error || locations.error || units.error}
          actions={
            incomplete && (
              <>
                <Button
                  type="button"
                  variant="secondary"
                  onClick={() => recoverCosts(false)}
                >
                  {t("Correct cost details")}
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  onClick={() => recoverCosts(true)}
                >
                  {t("Continue with incomplete cost information")}
                </Button>
              </>
            )
          }
        />
        {message && <p role="alert">{message}</p>}
        <div className="v7-wizard-actions">
          <div className="v7-selected-caption">
            {selected ? (
              <>
                <ProductImage product={selected} />
                <span>{String(selected.name)}</span>
              </>
            ) : (
              <span>{t("Choose a product to continue")}</span>
            )}
          </div>
          {step > 0 && !review && (
            <Button
              type="button"
              variant="secondary"
              onClick={() => setStep(step - 1)}
            >
              {t("Back")}
            </Button>
          )}
          {review ? (
            <Button
              key="confirm-registration"
              id="confirm-registration"
              type="submit"
              disabled={command.pending || !product || !place}
            >
              {t(
                command.pending
                  ? "Saving…"
                  : context === "THIRD_PARTY"
                    ? "Submit storage request"
                    : "Confirm product",
              )}
            </Button>
          ) : (
            <Button
              key="advance-registration"
              type="button"
              disabled={!product}
              onClick={(event) => {
                event.preventDefault();
                advance();
              }}
            >
              {t(step === 2 ? "Review details" : "Continue")}
            </Button>
          )}
        </div>
      </form>
    </>
  );
}
