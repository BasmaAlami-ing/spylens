// ---------------------------------------------------------------------------
// Prédiction dans le tableau de bord : prévision ARIMA (US24) et probabilité de baisse XGBoost (US25)
// Les calculs sont faits par le moteur Python ; ce module prépare seulement l'affichage.
// ---------------------------------------------------------------------------

/** Réponse de GET /products/{id}/forecast */
export interface Forecast {
  productId: number;
  currency: string | null;
  method: string;              // « ARIMA(2,1,2) », « ARIMA(0,1,1)+dérive » ou « NAIVE »
  horizon: number;
  lastPrice: number;
  lastDate: string;
  naive: number;
  historyDays: number;
  reason: string | null;       // raison du repli sur la prévision naïve
  expectedChangePct: number;
  trend: "BAISSE" | "HAUSSE" | "STABLE";
  points: { date: string; price: number; lower: number; upper: number }[];
}

/** Réponse de GET /products/{id}/drop-probability */
export interface DropProbability {
  productId: number;
  probability: number | null;  // null : historique trop court
  level: "FORTE" | "MOYENNE" | "FAIBLE" | null;
  horizonDays: number;
  dropThresholdPct: number;
  historyDays: number;
  reason: string | null;
  modelTrainedAt: string | null;
  reasons: { feature: string; text: string; effect: "HAUSSE" | "BAISSE" }[];
}

/** Une ligne du graphique : prix relevé (historique) et/ou prévision avec son intervalle à 80 %. */
export interface ChartRow {
  t: number;
  price?: number;
  forecast?: number;
  band?: [number, number];
}

type Tone = "green" | "red" | "amber" | "gray" | "violet";

/** Date « AAAA-MM-JJ » de la prévision, placée à midi pour être au milieu du jour sur l'axe. */
export const dayTime = (date: string): number => new Date(`${date}T12:00:00`).getTime();

/**
 * Ajoute la prévision après l'historique. La ligne en pointillés part du dernier prix connu
 * (à « maintenant ») pour prolonger la courbe sans trou.
 */
export function mergeForecast(
  history: { t: number; price: number }[],
  forecast: Forecast | null,
  now: number,
  currentPrice: number | null,
): ChartRow[] {
  const rows: ChartRow[] = history.map((p) => ({ t: p.t, price: p.price }));
  if (!forecast || forecast.points.length === 0) return rows;

  const start = currentPrice ?? history[history.length - 1]?.price ?? forecast.lastPrice;
  const joinAt = Math.max(now, history[history.length - 1]?.t ?? now);
  const join = rows.find((r) => r.t === joinAt);
  if (join) {
    join.forecast = start;
    join.band = [start, start];
  } else {
    rows.push({ t: joinAt, forecast: start, band: [start, start] });
  }
  for (const p of forecast.points) {
    const t = dayTime(p.date);
    if (t <= joinAt) continue;
    rows.push({ t, forecast: p.price, band: [p.lower, p.upper] });
  }
  return rows.sort((a, b) => a.t - b.t);
}

/** Dernier instant affiché sur l'axe : la fin de la prévision s'il y en a une. */
export function chartEnd(to: number, forecast: Forecast | null): number {
  const last = forecast?.points[forecast.points.length - 1];
  return last ? Math.max(to, dayTime(last.date)) : to;
}

export function trendInfo(trend: Forecast["trend"]): { label: string; tone: Tone } {
  if (trend === "BAISSE") return { label: "En baisse", tone: "green" };
  if (trend === "HAUSSE") return { label: "En hausse", tone: "red" };
  return { label: "Stable", tone: "gray" };
}

export function levelInfo(level: NonNullable<DropProbability["level"]>): { label: string; tone: Tone } {
  if (level === "FORTE") return { label: "Probabilité forte", tone: "green" };
  if (level === "MOYENNE") return { label: "Probabilité moyenne", tone: "amber" };
  return { label: "Probabilité faible", tone: "gray" };
}

export const isNaive = (f: Forecast): boolean => f.method.toUpperCase().startsWith("NAIVE");

export function methodLabel(f: Forecast): string {
  return isNaive(f) ? "prévision naïve (dernier prix connu)" : f.method;
}

/** « +0,8 % », « −3,4 % », « 0 % » */
export function signedPct(v: number): string {
  const r = Math.round(v * 10) / 10;
  if (r === 0) return "0 %";
  return `${r > 0 ? "+" : "−"}${Math.abs(r).toLocaleString("fr-FR", { maximumFractionDigits: 1 })} %`;
}

/** Probabilité 0–1 en pourcentage entier. */
export const percent = (p: number): number => Math.round(p * 100);

/** Message d'erreur lisible : l'API renvoie un détail technique quand le moteur Python ne répond pas (503). */
export function friendlyError(message: string): string {
  if (/python|injoignable|indisponible/i.test(message)) return "le moteur Python ne répond pas, réessayez dans un instant";
  return message;
}
