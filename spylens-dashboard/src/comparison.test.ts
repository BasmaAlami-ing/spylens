import { describe, expect, it } from "vitest";
import { ComparisonRow, sortRows, summarize } from "./comparison";

function row(storeDomain: string, price: number | null, extra: Partial<ComparisonRow> = {}): ComparisonRow {
  return {
    productId: Math.floor(Math.random() * 1e6), storeDomain, title: "Chaise", url: "#",
    price, currency: "EUR", inStock: true, collectedAt: null,
    reference: false, cheapest: false, currencyDiffers: false, matchScore: 1, matchStatus: "AUTO",
    ...extra,
  };
}

const stores = (rows: ComparisonRow[]) => rows.map((r) => r.storeDomain);

describe("US28 — tri par prix", () => {
  const rows = [
    row("c-shop.fr", 120),
    row("sans-prix.fr", null),
    row("a-shop.fr", 89.9),
    row("us-shop.com", 70, { currency: "USD", currencyDiffers: true }),
    row("b-shop.fr", 135),
  ];

  it("trie du moins cher au plus cher par défaut", () => {
    expect(stores(sortRows(rows))).toEqual(["a-shop.fr", "c-shop.fr", "b-shop.fr", "us-shop.com", "sans-prix.fr"]);
  });

  it("trie du plus cher au moins cher en sens décroissant", () => {
    expect(stores(sortRows(rows, "desc"))).toEqual(["b-shop.fr", "c-shop.fr", "a-shop.fr", "us-shop.com", "sans-prix.fr"]);
  });

  it("garde les prix inconnus en dernier dans les deux sens", () => {
    expect(sortRows(rows, "asc").at(-1)?.price).toBeNull();
    expect(sortRows(rows, "desc").at(-1)?.price).toBeNull();
  });

  it("place les autres devises après les prix comparables, même s'ils sont plus bas", () => {
    const sorted = sortRows(rows, "asc");
    expect(sorted.findIndex((r) => r.currencyDiffers)).toBe(3);
  });

  it("départage les prix égaux par le nom de la boutique", () => {
    expect(stores(sortRows([row("zeta.fr", 50), row("alpha.fr", 50)]))).toEqual(["alpha.fr", "zeta.fr"]);
    expect(stores(sortRows([row("zeta.fr", 50), row("alpha.fr", 50)], "desc"))).toEqual(["alpha.fr", "zeta.fr"]);
  });

  it("ne modifie pas le tableau reçu", () => {
    const copy = [...rows];
    sortRows(rows, "desc");
    expect(rows).toEqual(copy);
  });
});

describe("US28 — résumé", () => {
  it("calcule l'écart sur les seuls prix comparables", () => {
    const s = summarize([
      row("a.fr", 89.9), row("b.fr", 135), row("c.fr", 120, { inStock: false }),
      row("us.com", 10, { currencyDiffers: true }), row("x.fr", null, { inStock: null }),
    ]);
    expect(s).toEqual({ stores: 5, min: 89.9, max: 135, spread: 45.1, spreadPct: 50, inStock: 3 });
  });

  it("renvoie des valeurs vides sans prix comparable", () => {
    expect(summarize([row("x.fr", null)])).toMatchObject({ min: null, max: null, spread: null, spreadPct: null });
  });
});
