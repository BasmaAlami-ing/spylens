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
