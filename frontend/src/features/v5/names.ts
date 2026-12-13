import type { Entity } from "@/types/api";
// Display metadata changes with the language; the selected record ID stays unchanged.
export function displayName(row: Entity, language: string) {
  return String(
    (language === "bn" && row.nameBn) || row.nameEn || row.name || "",
  );
}
