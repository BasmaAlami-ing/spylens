import { describe, expect, it } from "vitest";
import { changeBadge, reasonFor, RecentChange, topChanges } from "./highlights";

const change = (productId: number, type: string, oldValue: number | null = null, newValue: number | null = null,
                occurredAt = "2026-12-31T10:00:00Z"): RecentChange => ({
  productId, type, oldValue, newValue, productTitle: `Produit ${productId}`, storeDomain: "boutique.example",
  image: null, occurredAt,
});

describe("À voir en premier", () => {
  it("prend d'abord un changement de chaque type, puis les plus fortes baisses, sans répéter un produit", () => {
    const top = topChanges([
      change(1, "PRICE_DROP", 100, 95), change(2, "PRICE_DROP", 100, 70), change(3, "OUT_OF_STOCK"),
      change(4, "PRICE_DROP", 649, 64.9), change(4, "PRICE_ANOMALY", 649, 64.9), change(5, "NEW_PRODUCT"),
    ]);
    expect(top.map((c) => [c.productId, c.type])).toEqual([
      [4, "PRICE_ANOMALY"], [2, "PRICE_DROP"], [3, "OUT_OF_STOCK"], [1, "PRICE_DROP"],
    ]);
    expect(topChanges([change(1, "PRICE_DROP", 100, 95), change(2, "PRICE_DROP", 100, 70)], 1)[0].productId).toBe(2);
    expect(topChanges([])).toEqual([]);
  });

  it("ne montre que le dernier relevé d'un produit : un prix anormal corrigé depuis n'est plus à voir", () => {
    const top = topChanges([
      change(4, "PRICE_RISE", 64.9, 649, "2026-12-31T10:00:00Z"),
      change(4, "PRICE_ANOMALY", 649, 64.9, "2026-12-30T10:00:00Z"),
      change(4, "PRICE_DROP", 649, 64.9, "2026-12-30T10:00:00Z"),
    ]);
    expect(top.map((c) => c.type)).toEqual(["PRICE_RISE"]);
  });

  it("affiche la variation du prix quand elle est connue, sinon le type du changement", () => {
    expect(changeBadge(change(1, "PRICE_DROP", 319.99, 279.99))).toBe("−12,5 %");
    expect(changeBadge(change(1, "OUT_OF_STOCK"))).toBe("Rupture de stock");
    expect(reasonFor(change(1, "OUT_OF_STOCK"))).toBe("Rupture chez boutique.example");
  });
});
