import { useState } from "react";
import { Leaf } from "lucide-react";
import { useApi } from "@/hooks/data";
import type { Entity, Page } from "@/types/api";

export const productImages: Record<string, string> = {
  Rice: "rice",
  Potato: "potato",
  Onion: "onion",
  Garlic: "garlic",
  Wheat: "wheat",
  Maize: "maize",
  Lentils: "lentils",
  Tomato: "tomato",
  Mango: "mango",
  Ginger: "ginger",
  Turmeric: "turmeric",
  Chilli: "chilli",
  Cabbage: "cabbage",
  Eggplant: "eggplant",
  Chickpea: "chickpea",
  "Sweet Potato": "sweet-potato",
  Taro: "taro",
  "Elephant Foot Yam": "elephant-foot-yam",
  "Mukhi Taro": "mukhi-taro",
  Paddy: "paddy",
  Barley: "barley",
  "Mung Bean": "mung-bean",
  "Grass Pea": "grass-pea",
  "Black Gram": "black-gram",
  "Mustard Seed": "mustard-seed",
  Sesame: "sesame",
  Peanut: "peanut",
  Soybean: "soybean",
  Pumpkin: "pumpkin",
  "Dried Coconut": "dried-coconut",
};
export function ProductImage({
  product,
  productId,
  className = "",
}: {
  product?: Entity;
  productId?: unknown;
  className?: string;
}) {
  const catalog = useApi<Page<Entity>>(
    "/v5/catalog/products?size=100",
    !product && !!productId,
  );
  const row = product || catalog.data?.items.find((p) => p.id === productId);
  const key = productImages[String(row?.catalogKey || "")];
  const [failed, setFailed] = useState("");
  return key && failed !== key ? (
    <img
      className={"product-image " + className}
      src={"/images/products/" + key + ".webp"}
      alt=""
      loading="lazy"
      decoding="async"
      onError={() => setFailed(key)}
    />
  ) : (
    <span
      className={"product-image image-fallback " + className}
      aria-hidden="true"
    >
      <Leaf size={24} />
    </span>
  );
}
