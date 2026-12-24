// Mise en forme commune (français)

export const EVENT_LABELS: Record<string, string> = {
  PRICE_DROP: "Baisse de prix",
  PRICE_RISE: "Hausse de prix",
  OUT_OF_STOCK: "Rupture de stock",
  BACK_IN_STOCK: "Retour en stock",
  NEW_PRODUCT: "Nouveau produit",
  PRODUCT_REMOVED: "Produit retiré",
  PRICE_ANOMALY: "Prix anormal",
};

export const EVENT_TONE: Record<string, "green" | "red" | "amber" | "blue" | "gray"> = {
  PRICE_DROP: "green",
  PRICE_RISE: "red",
  OUT_OF_STOCK: "red",
  BACK_IN_STOCK: "green",
  NEW_PRODUCT: "blue",
  PRODUCT_REMOVED: "gray",
  PRICE_ANOMALY: "amber",
};

const nf = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 2, maximumFractionDigits: 2 });

export function formatPrice(value: number | null | undefined, currency: string | null = "EUR"): string {
  if (value == null) return "—";
  const symbol = currency === "EUR" ? "€" : currency === "USD" ? "$" : currency ?? "";
  return `${nf.format(value)} ${symbol}`.trim();
}

/** Prix d'une graduation : « 320 € » s'il est entier, « 12,50 € » sinon. */
export function formatRoundPrice(value: number, currency: string | null = "EUR"): string {
  const text = formatPrice(value, currency);
  return Number.isInteger(value) ? text.replace(",00", "") : text;
}

export function formatDateTime(iso: string): string {
  const d = new Date(iso);
  return isNaN(d.getTime())
    ? iso
    : d.toLocaleString("fr-FR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });
}

/** « −23,1 % », « +5 % », « 0 % » ; null → « — ». */
export function formatChange(pct: number | null | undefined): string {
  if (pct == null) return "—";
  const rounded = Math.round(pct * 10) / 10;
  if (rounded === 0) return "0 %";
  const sign = rounded > 0 ? "+" : "−";
  return `${sign}${Math.abs(rounded).toLocaleString("fr-FR", { maximumFractionDigits: 1 })} %`;
}

export function formatFullDate(iso: string): string {
  const d = new Date(iso);
  return isNaN(d.getTime())
    ? iso
    : d.toLocaleString("fr-FR", { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" });
}

export function plural(n: number, singular: string, pluralForm = singular + "s"): string {
  return `${n} ${n > 1 ? pluralForm : singular}`;
}

/** Variation d'une période à l'autre : « +40 % », « −25 % », « stable », « nouveau » (rien avant). */
export function periodDelta(current: number, previous: number): { text: string; dir: "up" | "down" | "flat" } {
  if (current === previous) return { text: "stable", dir: "flat" };
  if (previous === 0) return { text: "nouveau", dir: "up" };
  const pct = Math.round(((current - previous) * 100) / previous);
  return pct > 0 ? { text: `+${pct} %`, dir: "up" } : pct < 0 ? { text: `−${Math.abs(pct)} %`, dir: "down" } : { text: "stable", dir: "flat" };
}

/** « 2026-12-12 » → « 12/12 » (axe du graphique d'activité). */
export function shortDay(isoDate: string): string {
  const [, m, d] = isoDate.split("-");
  return d && m ? `${d}/${m}` : isoDate;
}

/** Sur la courbe de prix, seules la dernière baisse et les baisses d'au moins 3 % ont une étiquette
 *  (les petites baisses régulières gardent leur point vert, sans texte qui se chevauche). */
export const LABELLED_DROP_PCT = 3;
export function showDropLabel(pct: number, latest: boolean): boolean {
  return latest || Math.abs(pct) >= LABELLED_DROP_PCT;
}
