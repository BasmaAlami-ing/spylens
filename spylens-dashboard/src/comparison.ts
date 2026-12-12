// US28 — tableau comparatif : types de l'API (US21/US22) et logique de tri, testée à part.

export interface ComparisonRow {
  productId: number;
  storeDomain: string;
  title: string;
  url: string;
  price: number | null;
  currency: string | null;
  inStock: boolean | null;
  collectedAt: string | null;
  reference: boolean;
  cheapest: boolean;
  currencyDiffers: boolean;
  matchScore: number;
  matchStatus: "REFERENCE" | "AUTO" | "CONFIRMED";
}

export interface Comparison {
  productId: number;
  title: string;
  currency: string | null;
  mixedCurrencies: boolean;
  rows: ComparisonRow[];
}

export type SortDir = "asc" | "desc";

/**
 * 0 = prix comparable (même devise), 1 = prix dans une autre devise, 2 = sans prix.
 * Ces groupes restent dans cet ordre quel que soit le sens du tri : on ne compare pas
 * des euros à des dollars, et un prix inconnu n'est ni le plus bas ni le plus haut.
 */
function group(r: ComparisonRow): number {
  if (r.price == null) return 2;
  return r.currencyDiffers ? 1 : 0;
}

export function sortRows(rows: ComparisonRow[], dir: SortDir = "asc"): ComparisonRow[] {
  const sign = dir === "asc" ? 1 : -1;
  return [...rows].sort((a, b) => {
    const g = group(a) - group(b);
    if (g !== 0) return g;
    if (a.price != null && b.price != null && a.price !== b.price) return sign * (a.price - b.price);
    return a.storeDomain.localeCompare(b.storeDomain, "fr");
  });
}

export interface Summary {
  stores: number;
  min: number | null;
  max: number | null;
  spread: number | null;
  spreadPct: number | null;
  inStock: number;
}

/** Résumé sur les prix comparables (même devise que le produit de départ). */
export function summarize(rows: ComparisonRow[]): Summary {
  const prices = rows.filter((r) => group(r) === 0).map((r) => r.price as number);
  const min = prices.length ? Math.min(...prices) : null;
  const max = prices.length ? Math.max(...prices) : null;
  const spread = min != null && max != null ? Math.round((max - min) * 100) / 100 : null;
  return {
    stores: new Set(rows.map((r) => r.storeDomain)).size,
    min,
    max,
    spread,
    spreadPct: spread != null && min ? Math.round((spread / min) * 100) : null,
    inStock: rows.filter((r) => r.inStock === true).length,
  };
}
