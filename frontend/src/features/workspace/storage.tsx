import { useLocalizedValidation } from "@/hooks/validation";
import { useState, type FormEvent } from "react";
import { Link } from "react-router-dom";
import {
  CheckCircle2,
  Leaf,
  Warehouse,
  ArrowLeft,
  ArrowRight,
} from "lucide-react";
import { useApi } from "@/hooks/data";
import { rows } from "@/api/client";
import { useSession } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import type { Entity, Page } from "@/types/api";
import {
  Card,
  PageHeading,
  ErrorPanel,
  Badge,
  Loading,
  Pager,
} from "@/components/common";
import { Button } from "@/components/ui/button";
import { ActionForm, field } from "@/components/forms";
import { FriendlyReference, receipt } from "@/components/lookup";
import { amount, date, today } from "@/utils/format";
import { Steps, useCommand, TextLink } from "./shared";
export function StoreWizard() {
  const { t } = useLocale();
  const validation = useLocalizedValidation();
  const { user } = useSession();
  const [step, setStep] = useState(0);
  const [search, setSearch] = useState("");
  const [product, setProduct] = useState("");
  const [quantity, setQuantity] = useState("");
  const [warehouse, setWarehouse] = useState("");
  const [harvest, setHarvest] = useState(today());
  const [lot, setLot] = useState("");
  const [duration, setDuration] = useState("30");
  const [result, setResult] = useState<Entity>();
  const command = useCommand();
  const [page, setPage] = useState(0);
  const products = useApi<Page<Entity>>(
    "/products?active=true&size=20&page=" +
      page +
      "&q=" +
      encodeURIComponent(search),
  );
  const warehouses = useApi<Page<Entity>>("/warehouses?active=true&size=100");
  const [selectedProduct, setSelectedProduct] = useState<Entity>();
  const selectedWarehouse = rows(warehouses.data).find(
    (w) => w.id === warehouse,
  );
  async function submit(e: FormEvent) {
    e.preventDefault();
    if (step < 3) {
      setStep(step + 1);
      return;
    }
    const response = await command.run<Entity>("/storage-requests", {
      productId: product,
      warehouseId: warehouse,
      quantityKg: quantity,
      ownProduce: user!.role === "FARMER",
      ...(user!.role === "FARMER"
        ? { harvestOn: harvest }
        : { supplierLotReference: lot }),
      ...(duration ? { intendedStorageDays: Number(duration) } : {}),
      notes: null,
    });
    if (response) {
      setResult(response);
      setStep(4);
    }
  }
  return (
    <>
      <PageHeading
        title="Store Products"
        description="Request storage in a few clear steps. Your warehouse team confirms receiving and storage."
      />
      <Steps
        labels={[
          "Choose product",
          "Enter quantity",
          "Choose warehouse",
          "Review request",
          "Submitted",
        ]}
        current={step}
      />
      {step === 4 ? (
        <Card className="success-receipt">
          <CheckCircle2 size={44} />
          <h2>{t("Your storage request has been submitted")}</h2>
          <p>
            {t(
              "The warehouse team will inspect your goods and review your request. Follow approval and receiving updates in My Requests.",
            )}
          </p>
          <strong>{receipt(result?.id)}</strong>
          <Badge value={result?.status} />
          <div className="actions">
            <TextLink to={"/my-requests?record=" + result?.id}>
              {t("View My Request")}
            </TextLink>
            <TextLink to="/">{t("Return Home")}</TextLink>
          </div>
        </Card>
      ) : (
        <form {...validation} onSubmit={submit} className="storage-wizard">
          <Card
            title={
              [
                "What product would you like to store?",
                "How much would you like to store?",
                "Where would you like to store it?",
                "Review your storage request",
              ][step]
            }
          >
            {step === 0 && (
              <>
                <label>
                  {t("Search products")}
                  <input
                    value={search}
                    onChange={(e) => {
                      setSearch(e.target.value);
                      setPage(0);
                    }}
                    placeholder={t("Search by product name")}
                  />
                </label>
                {products.isLoading ? (
                  <Loading />
                ) : (
                  <div className="choice-grid">
                    {rows(products.data).map((p) => (
                      <label
                        key={String(p.id)}
                        className={
                          "choice-card " + (product === p.id ? "selected" : "")
                        }
                      >
                        <input
                          type="radio"
                          name="product"
                          required
                          value={String(p.id)}
                          checked={product === p.id}
                          onChange={() => {
                            setProduct(String(p.id));
                            setSelectedProduct(p);
                          }}
                        />
                        <Leaf />
                        <span>
                          <strong>{String(p.name)}</strong>
                          <small>
                            {t("Category")}:{" "}
                            <FriendlyReference
                              value={p.categoryId}
                              kind="category"
                            />
                          </small>
                        </span>
                      </label>
                    ))}
                  </div>
                )}
                <Pager page={page} onPage={setPage} data={products.data} />
                <ErrorPanel error={products.error} />
              </>
            )}
            {step === 1 && (
              <div className="form-grid">
                <label>
                  {t("Quantity in kilograms")}
                  <input
                    type="number"
                    step="0.001"
                    min="0.001"
                    value={quantity}
                    required
                    onChange={(e) => setQuantity(e.target.value)}
                  />
                  <small>
                    {t(
                      "The warehouse checks the actual received quantity before storage.",
                    )}
                  </small>
                </label>
                <label>
                  {t("Expected storage duration (days)")}
                  <input
                    type="number"
                    min="1"
                    max="365"
                    value={duration}
                    onChange={(e) => setDuration(e.target.value)}
                  />
                </label>
                {user!.role === "FARMER" ? (
                  <label>
                    {t("Harvest date")}
                    <input
                      type="date"
                      required
                      max={today()}
                      value={harvest}
                      onChange={(e) => setHarvest(e.target.value)}
                    />
                  </label>
                ) : (
                  <label>
                    {t("Supplier or lot reference")}
                    <input
                      value={lot}
                      required
                      onChange={(e) => setLot(e.target.value)}
                    />
                    <small>
                      {t(
                        "Use the reference you received with this commercial stock.",
                      )}
                    </small>
                  </label>
                )}
              </div>
            )}
            {step === 2 && (
              <>
                <div className="choice-grid">
                  {rows(warehouses.data).map((w) => (
                    <label
                      className={
                        "choice-card " + (warehouse === w.id ? "selected" : "")
                      }
                      key={String(w.id)}
                    >
                      <input
                        type="radio"
                        name="warehouse"
                        required
                        checked={warehouse === w.id}
                        onChange={() => setWarehouse(String(w.id))}
                      />
                      <Warehouse />
                      <span>
                        <strong>{String(w.name)}</strong>
                        <small>{String(w.location)}</small>
                        {w.availableCapacityKg !== undefined && (
                          <small>
                            {t("Available capacity")}:{" "}
                            {amount(w.availableCapacityKg, "kg")}
                          </small>
                        )}
                      </span>
                    </label>
                  ))}
                </div>
                <p className="notice">
                  {t(
                    "The warehouse team selects a suitable storage unit after inspection. Space is not reserved by this request.",
                  )}
                </p>
                <ErrorPanel error={warehouses.error} />
              </>
            )}
            {step === 3 && (
              <>
                <dl className="review-list">
                  <div>
                    <dt>{t("Product")}</dt>
                    <dd>{String(selectedProduct?.name)}</dd>
                  </div>
                  <div>
                    <dt>{t("Quantity")}</dt>
                    <dd>{amount(quantity, "kg")}</dd>
                  </div>
                  <div>
                    <dt>{t("Warehouse")}</dt>
                    <dd>{String(selectedWarehouse?.name)}</dd>
                  </div>
                  <div>
                    <dt>{t("Expected days")}</dt>
                    <dd>{duration || t("Not provided")}</dd>
                  </div>
                  <div>
                    <dt>{t("Estimated storage cost")}</dt>
                    <dd>{t("Available after allocation")}</dd>
                  </div>
                </dl>
                <p className="notice">
                  {t(
                    "The storage rate is confirmed at deposit. This application is a request, not confirmation that your products are already stored.",
                  )}
                </p>
              </>
            )}
            <ErrorPanel error={command.error} />
            <div className="wizard-footer">
              {step > 0 ? (
                <Button
                  type="button"
                  variant="secondary"
                  onClick={() => setStep(step - 1)}
                  disabled={command.pending}
                >
                  <ArrowLeft size={17} />
                  {t("Back")}
                </Button>
              ) : (
                <Link to="/">{t("Cancel")}</Link>
              )}
              <Button
                type="submit"
                disabled={
                  command.pending ||
                  (step === 0 && !product) ||
                  (step === 2 && !warehouse)
                }
              >
                {t(
                  command.pending
                    ? "Submitting…"
                    : step === 3
                      ? "Submit storage request"
                      : "Continue",
                )}
                <ArrowRight size={17} />
              </Button>
            </div>
          </Card>
        </form>
      )}
    </>
  );
}
export function RequestTracking() {
  const { t } = useLocale();
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState(
    new URLSearchParams(location.search).get("record") || "",
  );
  const requests = useApi<Page<Entity>>(
    "/storage-requests?size=20&page=" + page,
  );
  const details = useApi<Entity>(
    selected ? "/storage-requests/" + selected : "",
    !!selected,
  );
  const history = useApi<Entity[]>(
    selected ? "/storage-requests/" + selected + "/history" : "",
    !!selected,
  );
  const inspections = useApi<Entity[]>(
    selected ? "/storage-requests/" + selected + "/inspections" : "",
    !!selected,
  );
  const help: Record<string, string> = {
    SUBMITTED:
      "The warehouse team needs to inspect your products and review this request.",
    APPROVED:
      "Approved. Arrange delivery with the warehouse team; receiving and storage still need confirmation.",
    DEPOSITED:
      "Your products have been received and stored. View My Products for your next step.",
    REJECTED:
      "The warehouse did not approve this request. Review the reason below.",
    CANCELLED: "This request was cancelled. No storage was created.",
  };
  return (
    <>
      <PageHeading
        title="My Requests"
        description="Follow each recorded step and see who needs to act next."
        action={<TextLink to="/store">{t("Store Products")}</TextLink>}
      />
      <ErrorPanel error={requests.error} />
      <div className="request-layout">
        <div className="request-list">
          {rows(requests.data).map((r) => (
            <button
              key={String(r.id)}
              className={
                "request-card " + (selected === r.id ? "selected" : "")
              }
              onClick={() => setSelected(String(r.id))}
            >
              <strong>
                <FriendlyReference kind="product" value={r.productId} />
              </strong>
              <span>
                {amount(r.quantityKg, "kg")} ·{" "}
                <FriendlyReference kind="warehouse" value={r.warehouseId} />
              </span>
              <Badge value={r.status} />
              <small>
                {receipt(r.id)} · {date(r.submittedAt)}
              </small>
            </button>
          ))}
          <Pager data={requests.data} page={page} onPage={setPage} />
          {!rows(requests.data).length && !requests.isLoading && (
            <p>
              {t("No storage requests yet. Store your first product to begin.")}
            </p>
          )}
        </div>
        {details.data ? (
          <Card title="Your request progress">
            <Badge value={details.data.status} />
            <p className="next-step">
              {t(
                help[String(details.data.status)] ||
                  "Review the recorded updates below.",
              )}
            </p>
            {!!details.data.decisionReason && (
              <p>{String(details.data.decisionReason)}</p>
            )}
            <ol className="status-timeline">
              {(history.data || []).map((event, index) => (
                <li key={index}>
                  <span className="timeline-dot" />
                  <div>
                    <strong>{t(String(event.toStatus))}</strong>
                    <small>{date(event.occurredAt)}</small>
                    {!!event.reason && <p>{t(String(event.reason))}</p>}
                  </div>
                </li>
              ))}
            </ol>
            <h3>{t("Recorded inspections")}</h3>
            {(inspections.data || []).map((i, index) => (
              <div className="notice-line" key={index}>
                <Badge value={i.condition} />
                <span>
                  {t("Inspection recorded")} · {date(i.inspectedAt)}
                </span>
              </div>
            ))}
            <div className="actions">
              {["SUBMITTED", "APPROVED"].includes(
                String(details.data.status),
              ) && (
                <ActionForm
                  title="Cancel request"
                  path={"/storage-requests/" + selected + "/cancel"}
                  fields={[field("reason", { label: "Reason" })]}
                />
              )}
              <TextLink to="/my-products">{t("My Products")}</TextLink>
            </div>
          </Card>
        ) : (
          <Card title="Track a request">
            <p>
              {t(
                "Choose a request to view its actual progress and next action.",
              )}
            </p>
          </Card>
        )}
      </div>
    </>
  );
}
