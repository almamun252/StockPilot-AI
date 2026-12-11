export function label(value: string) {
  return value
    .replace(/([a-z])([A-Z])/g, "$1 $2")
    .replaceAll("_", " ")
    .replace(/^./, (c) => c.toUpperCase());
}
export function amount(value: unknown, suffix = "BDT") {
  if (value === null || value === undefined || value === "")
    return "Unavailable";
  return `${String(value)} ${suffix}`;
}
export function date(value: unknown) {
  if (!value) return "—";
  const s = String(value);
  if (/^\d{4}-\d{2}-\d{2}$/.test(s)) return s;
  const d = new Date(s);
  return Number.isNaN(d.valueOf())
    ? s
    : new Intl.DateTimeFormat("en-GB", {
        timeZone: "Asia/Dhaka",
        dateStyle: "medium",
        timeStyle: "short",
      }).format(d);
}
export const today = () =>
  new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Dhaka",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
export const instant = () => new Date().toISOString().replace(/\.\d{3}Z$/, "Z");
export function short(value: unknown) {
  const s = String(value || "");
  return s.length > 24 ? s.slice(0, 8) + "…" + s.slice(-5) : s;
}
// Floating-point conversion is used only to position chart geometry, never for business calculations.
export function plot(value: unknown) {
  if (value === null || value === undefined || value === "") return null;
  const n = Number(value);
  return Number.isFinite(n) ? n : null;
}
