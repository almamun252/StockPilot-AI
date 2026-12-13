import { focusField, useLocalizedValidation } from "@/hooks/validation";
import { useOptions, pathKind, kindFor } from "./lookup";
import { useRef, useState, useId, type FormEvent } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { feedback, fieldMessage } from "@/api/feedback";
import { api, params, rows, ApiError } from "@/api/client";
import { useApi } from "@/hooks/data";
import { usePasswordPolicy } from "@/features/auth/password-policy";
import { useLocale } from "@/i18n/provider";
import { label, instant } from "@/utils/format";
import type { Entity, Page } from "@/types/api";
import { Button } from "./ui/button";
import { Modal } from "./ui/dialog";
import { ErrorPanel, Details } from "./common";
export interface Field {
  name: string;
  label?: string;
  type?:
    | "text"
    | "password"
    | "email"
    | "date"
    | "instant"
    | "integer"
    | "decimal"
    | "boolean"
    | "textarea"
    | "select"
    | "multi";
  options?: string[];
  optionLabels?: Record<string, string>;
  lookup?: string;
  required?: boolean;
  initial?: unknown;
  hint?: string;
  min?: number | string;
  max?: number | string;
}
export function Reference({
  path,
  value,
  onChange,
  required = false,
  id,
  label: accessibleLabel = "Choose record",
  name, describedBy, invalid,
}: {
  path: string;
  value: string;
  onChange: (v: string) => void;
  required?: boolean;
  id?: string;
  label?: string;
  name?: string;
  describedBy?: string;
  invalid?: boolean;
}) {
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const { t } = useLocale();
  const q = useOptions(pathKind(path), search, page);
  const selected = useOptions(value ? pathKind(path) : null, value);
  const list = q.data || [];
  return (
    <div className="reference">
      <input
        aria-label={t("Search reference options")}
        placeholder={t("Search by name…")}
        value={search}
        onChange={(e) => {
          setSearch(e.target.value);
          setPage(0);
        }}
      />
      <select
        id={id}
        name={name}
        aria-describedby={describedBy}
        aria-invalid={invalid}
        aria-label={accessibleLabel}
        required={required}
        value={value}
        onChange={(e) => onChange(e.target.value)}
      >
        <option value="">{t("Choose a record")}</option>
        {value &&
          !list.some((v) => v.id === value) &&
          selected.data
            ?.filter((v) => v.id === value)
            .map((v) => (
              <option key={v.id} value={v.id}>
                {v.label}
              </option>
            ))}
        {list.map((v) => (
          <option key={v.id} value={v.id}>
            {v.label}
          </option>
        ))}
      </select>
      <div className="reference-footer">
        <button
          type="button"
          disabled={page === 0}
          onClick={() => setPage(page - 1)}
        >
          {t("Previous options")}
        </button>
        <button
          type="button"
          disabled={list.length < 100}
          onClick={() => setPage(page + 1)}
        >
          {t("More options")}
        </button>
      </div>
      {q.error && (
        <small className="danger">{t("Options unavailable. Try again.")}</small>
      )}
    </div>
  );
}
export function Fields({
  fields,
  value,
  setValue,
  errors = {},
}: {
  fields: Field[];
  value: Record<string, unknown>;
  setValue: (v: Record<string, unknown>) => void;
  errors?: Record<string,string>;
}) {
  const { t } = useLocale();
  const passwordPolicy = usePasswordPolicy(
    fields.some((f) => f.type === "password"),
  );
  const formId = useId();
  return (
    <div className="form-grid">
      {fields.map((f) => {
        const id = `${formId}-${f.name}`;
        const error = errors[f.name];
        const describedBy = error ? id+"-error" : undefined;
        const attributes = { id, name:f.name, "aria-invalid":error ? true : undefined, "aria-describedby":describedBy };
        const positive = f.type==="decimal" && /^(?:quantity|received|accepted|capacity|releaseQuantity|requestedQuantity)Kg$/.test(f.name);
        return (
        <label key={f.name} className={f.type === "textarea" ? "full" : ""}>
          <span>
            {t(f.label || label(f.name))}
            {f.required !== false && " *"}
          </span>
          {f.lookup || (kindFor(f.name) && /Id$/.test(f.name) && !f.type) ? (
            <Reference
              id={id} name={f.name} describedBy={describedBy} invalid={!!error}
              label={t(f.label || label(f.name))}
              path={
                f.lookup ||
                (
                  {
                    person: "/users",
                    product: "/products",
                    warehouse: "/warehouses",
                    unit: "/storage-units",
                    batch: "/batches",
                    release: "/releases",
                    invoice: "/invoices",
                    market: "/markets",
                    forecast: "/forecasts",
                    intent: "/sale-intents",
                    request: "/storage-requests",
                  } as Record<string, string>
                )[kindFor(f.name) || ""]
              }
              value={String(value[f.name] ?? "")}
              required={f.required !== false}
              onChange={(v) => setValue({ ...value, [f.name]: v })}
            />
          ) : f.type === "boolean" ? (
            <select
              {...attributes}
              value={String(value[f.name] ?? "")}
              required={f.required !== false}
              onChange={(e) => setValue({ ...value, [f.name]: e.target.value })}
            >
              <option value="">{t("Choose")}</option>
              <option value="true">{t("Yes")}</option>
              <option value="false">{t("No")}</option>
            </select>
          ) : f.type === "select" || f.type === "multi" ? (
            <select
              {...attributes}
              multiple={f.type === "multi"}
              required={f.required !== false}
              value={
                f.type === "multi"
                  ? Array.isArray(value[f.name])
                    ? (value[f.name] as string[])
                    : []
                  : String(value[f.name] ?? "")
              }
              onChange={(e) =>
                setValue({
                  ...value,
                  [f.name]:
                    f.type === "multi"
                      ? Array.from(e.target.selectedOptions, (o) => o.value)
                      : e.target.value,
                })
              }
            >
              {f.type !== "multi" && <option value="">{t("Choose")}</option>}
              {f.options?.map((o) => (
                <option value={o} key={o}>
                  {t(f.optionLabels?.[o] || o)}
                </option>
              ))}
            </select>
          ) : f.type === "textarea" ? (
            <textarea
              {...attributes}
              required={f.required !== false}
              value={String(value[f.name] ?? "")}
              maxLength={1000}
              onChange={(e) => setValue({ ...value, [f.name]: e.target.value })}
            />
          ) : (
            <input
              {...attributes}
              type={
                f.type === "instant"
                  ? "datetime-local"
                  : f.type === "decimal"
                    ? "text"
                    : f.type === "integer"
                      ? "number"
                      : f.type || "text"
              }
              step={f.type === "instant" ? 1 : undefined}
              inputMode={f.type === "decimal" ? "decimal" : undefined}
              pattern={
                positive ? "(?=[0-9.]*[1-9])[0-9]+([.][0-9]{1,3})?"
                  : f.type === "decimal"
                  ? f.name.includes("Celsius")
                    ? "-?[0-9]+([.][0-9]+)?"
                    : "[0-9]+([.][0-9]+)?"
                  : undefined
              }
              data-positive={positive}
              placeholder={positive ? t("For example, 25") : f.type === "decimal" && /Bdt$/.test(f.name) ? t("For example, 0") : undefined}
              minLength={
                f.type === "password"
                  ? f.name === "currentPassword"
                    ? 1
                    : (passwordPolicy.data?.minimumLength ?? 12)
                  : undefined
              }
              maxLength={f.type === "password" ? 128 : undefined}
              min={f.min}
              max={f.max}
              required={f.required !== false}
              autoComplete={
                f.type === "password"
                  ? f.name === "currentPassword"
                    ? "current-password"
                    : "new-password"
                  : "off"
              }
              value={String(value[f.name] ?? "")}
              onChange={(e) => setValue({ ...value, [f.name]: e.target.value })}
            />
          )}{" "}
          {f.type === "instant" && (
            <small>
              {t("Use your device’s local time.")}
            </small>
          )}
          {f.type === "password" && f.name !== "currentPassword" && (
            <small>
              {passwordPolicy.data?.minimumLength ?? 12}–128 {t("characters")}
            </small>
          )}
          {f.hint && <small>{t(f.hint)}</small>}
          {error && <small className="inline-validation" id={describedBy}>{t(fieldMessage(error))}</small>}
        </label>
        );
      })}
    </div>
  );
}
export function payload(fields: Field[], value: Record<string, unknown>) {
  const body: Record<string, unknown> = {};
  for (const f of fields) {
    const v = value[f.name];
    if (v === undefined || v === null || v === "") {
      if (f.required !== false) body[f.name] = v;
      continue;
    }
    body[f.name] =
      f.type === "boolean"
        ? v === true || v === "true"
        : f.type === "integer"
          ? Number(v)
          : f.type === "instant"
            ? new Date(String(v)).toISOString().replace(/\.\d{3}Z$/, "Z")
            : v;
  }
  return body;
}
export function ActionForm({
  title,
  path,
  method = "POST",
  fields = [],
  initial = {},
  fixed = {},
  version,
  onDone,
  confirmation = "Review the details carefully. This operation will update the corresponding record.",
  omitBody = false,
  compactReceipt = false,
}: {
  title: string;
  path: string;
  method?: string;
  fields?: Field[];
  initial?: Entity;
  fixed?: Entity;
  version?: number;
  onDone?: (r: Entity) => void;
  confirmation?: string;
  omitBody?: boolean;
  compactReceipt?: boolean;
}) {
  const { t } = useLocale();
  const validation = useLocalizedValidation();
  const [open, setOpen] = useState(false);
  const [confirm, setConfirm] = useState(false);
  const [value, setValue] = useState<Record<string, unknown>>(() =>
    Object.fromEntries(
      fields.map((f) => [f.name, initial[f.name] ?? f.initial ?? ""]),
    ),
  );
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<unknown>();
  const [result, setResult] = useState<Entity>();
  const key = useRef("");
  const fingerprint = useRef("");
  const client = useQueryClient();
  const busy = useRef(false);
  const form = useRef<HTMLFormElement>(null);
  const issue = feedback(error);
  const labels = Object.fromEntries(fields.map(field => [field.name,field.label || label(field.name)]));
  async function submit() {
    if (busy.current) return;
    busy.current = true;
    setPending(true);
    setError(undefined);
    const body = omitBody ? undefined : { ...payload(fields, value), ...fixed };
    const print = JSON.stringify({ body, path, method, version });
    if (fingerprint.current !== print) {
      fingerprint.current = print;
      key.current = crypto.randomUUID();
    }
    try {
      const response = await api<Entity>(path, {
        method,
        body,
        key: key.current,
        version,
      });
      setResult(response || { status: "COMPLETED" });
      setConfirm(false);
      // Keep the receipt mounted until dismissed, even when the action changes record status.
      await client.invalidateQueries({
        queryKey: ["api"],
        refetchType: "none",
      });
      key.current = "";
      fingerprint.current = "";
    } catch (e) {
      setError(e);
      const codeFields = Object.keys(feedback(e).fields);
      const first = fields.find(field => codeFields.includes(field.name));
      if (first) {
        setConfirm(false);
        window.requestAnimationFrame(() => focusField(form.current?.elements.namedItem(first.name) as HTMLElement | null));
      }
      if (e instanceof ApiError && e.status === 412) {
        await client.invalidateQueries({ queryKey: ["api"] });
      }
      if (e instanceof ApiError && e.status !== 0 && e.status < 500) {
        key.current = "";
        fingerprint.current = "";
      }
    } finally {
      busy.current = false;
      setPending(false);
    }
  }
  return (
    <>
      <Button
        variant="secondary"
        onClick={() => {
          setOpen(true);
          setResult(undefined);
          setError(undefined);
          setConfirm(false);
        }}
      >
        {t(title)}
      </Button>
      <Modal
        open={open}
        onOpenChange={(v) => {
          if (!pending) {
            setOpen(v);
            if (!v && result) {
              void client.invalidateQueries({ queryKey: ["api"] });
              onDone?.(result);
            }
          }
        }}
        title={t(title)}
        description={confirmation}
      >
        {result ? (
          <>
            <div className="success" role="status">
              {t("Request completed.")}
            </div>
            {!compactReceipt && <Details data={result} />}
            <Button
              onClick={() => {
                setOpen(false);
                void client.invalidateQueries({ queryKey: ["api"] });
                onDone?.(result);
              }}
            >
              {t("Done")}
            </Button>
          </>
        ) : (
          <form
            ref={form}
            {...validation}
            onSubmit={(e: FormEvent) => {
              e.preventDefault();
              setConfirm(true);
            }}
          >
            <Fields
              fields={fields}
              value={value}
              errors={issue.fields}
              setValue={(v) => {
                setValue(v);
                setConfirm(false);
                setError(undefined);
              }}
            />
            <ErrorPanel error={error} fieldLabels={labels} retry={issue.retryable && confirm && !pending ? ()=>void submit() : undefined}/>
            {confirm ? (
              <div className="confirm-box">
                <strong>{t("Confirm")}</strong>
                <p>{confirmation}</p>
                {version !== undefined && !compactReceipt && (
                  <p>
                    Batch version: {version}. A changed version requires
                    refreshing.
                  </p>
                )}
                <div className="actions">
                  <Button disabled={pending} type="button" onClick={submit}>
                    {pending ? t("Processing…") : t("Confirm")}
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    disabled={pending}
                    onClick={() => setConfirm(false)}
                  >
                    {t("Cancel")}
                  </Button>
                </div>
              </div>
            ) : (
              <Button type="submit">{t("Continue")}</Button>
            )}
          </form>
        )}
      </Modal>
    </>
  );
}
export const field = (name: string, extra: Partial<Field> = {}): Field => ({
  name,
  ...extra,
});
export const decimal = (name: string, extra: Partial<Field> = {}): Field =>
  field(name, { type: "decimal", ...extra });
export const reference = (
  name: string,
  lookup: string,
  extra: Partial<Field> = {},
): Field => field(name, { lookup, ...extra });
export const select = (
  name: string,
  options: string[],
  extra: Partial<Field> = {},
): Field => field(name, { type: "select", options, ...extra });
export const storageTypes = ["GENERAL", "COLD", "REFRIGERATED", "VENTILATED"];
