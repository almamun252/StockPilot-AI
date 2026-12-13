import { useState } from "react";
import { Check, Search, X } from "lucide-react";
import { useApi } from "@/hooks/data";
import { useLocale } from "@/i18n/provider";
import { useStocks } from "@/features/v4/shared";
import { displayName } from "@/features/v5/names";
import { ProductImage } from "./ProductImage";
import type { Entity, Page } from "@/types/api";

export function ProductPicker({
  products,
  selected,
  onSelect,
}: {
  products: Entity[];
  selected: string;
  onSelect: (id: string) => void;
}) {
  const { t, language } = useLocale();
  const categories = useApi<Page<Entity>>(
    "/v5/catalog/product-categories?size=100",
  );
  const stocks = useStocks();
  const [search, setSearch] = useState(""),
    [category, setCategory] = useState("");
  const recent = [
    ...new Set(
      [...(stocks.data || [])]
        .sort((a, b) =>
          String(b.row.created_at || b.stored).localeCompare(
            String(a.row.created_at || a.stored),
          ),
        )
        .map((s) => s.product),
    ),
  ].slice(0, 5);
  const available = products.filter(
    (p) => p.active !== false && p.active !== 0,
  );
  const filtered = available.filter(
    (p) =>
      (!category || (p.categoryId || p.category_id) === category) &&
      [
        p.name,
        p.nameEn,
        p.nameBn,
        ...(Array.isArray(p.aliases) ? p.aliases : []),
      ]
        .join(" ")
        .toLocaleLowerCase()
        .includes(search.trim().toLocaleLowerCase()),
  );
  const choose = (p: Entity) => (
    <button
      type="button"
      className={"v7-picker-item " + (selected === p.id ? "selected" : "")}
      key={String(p.id)}
      aria-pressed={selected === p.id}
      onClick={() => onSelect(String(p.id))}
    >
      <ProductImage product={p} />
      <span>{String(p.name)}</span>
      {selected === p.id && (
        <Check size={17} className="selection-tick" aria-hidden />
      )}
    </button>
  );
  return (
    <div className="v7-picker">
      <label className="v7-search">
        <Search size={18} aria-hidden />
        <input
          type="search"
          aria-label={t("Search products")}
          placeholder={t("Search products")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        {search && (
          <button
            type="button"
            aria-label={t("Clear search")}
            onClick={() => setSearch("")}
          >
            <X size={18} />
          </button>
        )}
      </label>
      <div
        className="v7-chips"
        role="group"
        aria-label={t("Product categories")}
      >
        <button
          type="button"
          aria-pressed={!category}
          onClick={() => setCategory("")}
        >
          {t("All")}
        </button>
        {categories.data?.items
          .filter((c) =>
            available.some((p) => (p.categoryId || p.category_id) === c.id),
          )
          .map((c) => (
            <button
              type="button"
              key={String(c.id)}
              aria-pressed={category === c.id}
              onClick={() => setCategory(String(c.id))}
            >
              {displayName(c, language)}
            </button>
          ))}
      </div>
      {!search && !category && recent.length > 0 && (
        <section className="v7-recents">
          <h3>{t("Recently Used")}</h3>
          <div className="v7-recent-grid">
            {recent
              .map((id) => available.find((p) => p.id === id))
              .filter((p): p is Entity => !!p)
              .map(choose)}
          </div>
        </section>
      )}
      <div className="v7-picker-grid">{filtered.map(choose)}</div>
      {!filtered.length && (
        <div className="v7-empty">
          <p>{t("No products match your search.")}</p>
          <button
            type="button"
            onClick={() => {
              setSearch("");
              setCategory("");
            }}
          >
            {t("Reset filters")}
          </button>
        </div>
      )}
    </div>
  );
}
