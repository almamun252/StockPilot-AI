export function label(value: string) {
  return value
    .replace(/([a-z])([A-Z])/g, "$1 $2")
    .replaceAll("_", " ")
    .replace(/^./, (c) => c.toUpperCase());
}
export function amount(value: unknown, suffix = "BDT") {
  if (value === null || value === undefined || value === "")
    return document.documentElement.lang === "bn" ? "তথ্য নেই" : "Unavailable";
  const text = String(value);
  if (!/^-?\d+(\.\d+)?$/.test(text))
    return document.documentElement.lang === "bn" ? "তথ্য নেই" : "Unavailable";
  const [whole, fraction = ""] = text.split(".");
  const formatted = new Intl.NumberFormat(
    document.documentElement.lang === "bn" ? "bn-BD" : "en-BD",
  ).format(BigInt(whole));
  const decimals = fraction.replace(/0+$/, "");
  const digits =
    document.documentElement.lang === "bn"
      ? decimals.replace(/\d/g, (d) => "০১২৩৪৫৬৭৮৯"[Number(d)])
      : decimals;
  const number =
    (whole === "-0" ? "-" : "") + formatted + (digits ? "." + digits : "");
  return suffix === "BDT"
    ? "৳" + number
    : number +
        " " +
        (document.documentElement.lang === "bn" && suffix === "kg"
          ? "কেজি"
          : suffix);
}
export function date(value: unknown) {
  if (!value) return "—";
  const s = String(value);
  const dateOnly = /^\d{4}-\d{2}-\d{2}$/.test(s);
  const d = new Date(dateOnly ? s + "T06:00:00Z" : s);
  return Number.isNaN(d.valueOf())
    ? s
    : new Intl.DateTimeFormat(
        document.documentElement.lang === "bn" ? "bn-BD" : "en-GB",
        {
          timeZone: "Asia/Dhaka",
          dateStyle: "medium",
          ...(dateOnly ? {} : { timeStyle: "short" as const }),
        },
      ).format(d);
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
