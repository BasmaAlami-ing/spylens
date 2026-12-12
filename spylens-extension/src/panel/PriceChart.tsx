import {
  LineChart, Line, XAxis, YAxis, Tooltip,
  ResponsiveContainer, ReferenceLine,
} from "recharts";

interface PricePoint {
  date: string;
  price: number;
  currency: string | null;
  inStock: boolean | null;
}

/** US24 — réponse de GET /products/{id}/forecast */
export interface Forecast {
  method: string;
  horizon: number;
  lastPrice: number;
  naive: number;
  reason: string | null;
  expectedChangePct: number;
  trend: "BAISSE" | "HAUSSE" | "STABLE";
  points: { date: string; price: number; lower: number; upper: number }[];
}

interface Props {
  points: PricePoint[];
  currency: string | null;
  /** US23 — dates (ISO) des relevés jugés anormaux */
  anomalies?: string[];
  /** US24 — prévision des 7 prochains jours */
  forecast?: Forecast | null;
  forecastError?: string;
}

interface ChartPoint {
  date: string;
  price?: number;
  forecast?: number;
  anomaly: boolean;
}

function shortDate(iso: string): string {
  // "2026-12-13" (jour) ou "2026-12-13T08:00:00Z" (instant)
  const day = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso);
  if (day) return `${Number(day[3])}/${Number(day[2])}`;
  const d = new Date(iso);
  return `${d.getDate()}/${d.getMonth() + 1}`;
}

/** Point rouge sur les prix anormaux (US23), rien ailleurs. */
function AnomalyDot(props: { cx?: number; cy?: number; index?: number; payload?: ChartPoint }) {
  const { cx, cy, index, payload } = props;
  if (!payload?.anomaly || cx == null || cy == null) return <g key={`dot-${index}`} />;
  return <circle key={`dot-${index}`} cx={cx} cy={cy} r={4} fill="#ef4444" stroke="#ffffff" strokeWidth={1.5} />;
}

const TREND_LABEL = { BAISSE: "tendance à la baisse ↘", HAUSSE: "tendance à la hausse ↗", STABLE: "prix stable →" };

export default function PriceChart({ points, currency, anomalies = [], forecast, forecastError }: Props) {
  if (points.length === 0) {
    return (
      <p style={{ fontSize: 12, color: "#94a3b8", textAlign: "center", padding: "12px 0" }}>
        Pas encore d'historique de prix.
      </p>
    );
  }

  // Ordre chronologique
  const anomalySet = new Set(anomalies);
  const data: ChartPoint[] = [...points]
    .reverse()
    .map((p) => ({ date: shortDate(p.date), price: p.price, anomaly: anomalySet.has(p.date) }));

  const prices = points.map((p) => p.price);
  const minPrice = Math.min(...prices);

  // Dernière baisse de prix (US13)
  let lastDrop = -1;
  for (let i = data.length - 1; i > 0; i--) {
    if ((data[i].price ?? 0) < (data[i - 1].price ?? 0)) { lastDrop = i; break; }
  }
  const dropDate = lastDrop >= 0 ? data[lastDrop].date : null;

  // US24 — la prévision prolonge la courbe en pointillés (reliée au dernier relevé)
  const showForecast = forecast && forecast.method !== "NAIVE" && forecast.points.length > 0;
  if (showForecast) {
    data[data.length - 1].forecast = data[data.length - 1].price;
    for (const p of forecast.points) data.push({ date: shortDate(p.date), forecast: p.price, anomaly: false });
  }

  const anomalyCount = data.filter((d) => d.anomaly).length;
  const sym = currency === "EUR" ? "€" : currency === "USD" ? "$" : currency ?? "";
  const fmt = (v: number) => `${v.toFixed(2)} ${sym}`.trim();
  const target = forecast?.points[forecast.points.length - 1];

  return (
    <div style={{ marginTop: 12 }}>
      <div style={{ fontSize: 11, color: "#64748b", fontWeight: 600, marginBottom: 4 }}>
        HISTORIQUE DES PRIX{showForecast ? " ET PRÉVISION" : ""}
      </div>
      <ResponsiveContainer width="100%" height={100}>
        <LineChart data={data} margin={{ top: 4, right: 4, left: -20, bottom: 0 }}>
          <XAxis dataKey="date" tick={{ fontSize: 10 }} tickLine={false} axisLine={false} />
          <YAxis
            tick={{ fontSize: 10 }}
            tickLine={false}
            axisLine={false}
            domain={["auto", "auto"]}
            tickFormatter={(v) => `${v}${sym}`}
          />
          <Tooltip
            formatter={(v, name) => [fmt(Number(v)), name === "forecast" ? "Prévision" : "Prix"]}
            labelFormatter={(l) => `Date : ${l}`}
            contentStyle={{ fontSize: 11, padding: "4px 8px" }}
          />
          {dropDate && (
            <ReferenceLine
              x={dropDate}
              stroke="#ef4444"
              strokeDasharray="3 3"
              label={{ value: "⬇", position: "top", fontSize: 10 }}
            />
          )}
          <Line
            type="monotone"
            dataKey="price"
            stroke="#3b82f6"
            strokeWidth={2}
            dot={AnomalyDot}
            activeDot={{ r: 4 }}
            isAnimationActive={false}
          />
          {showForecast && (
            <Line
              type="monotone"
              dataKey="forecast"
              stroke="#8b5cf6"
              strokeWidth={2}
              strokeDasharray="4 3"
              dot={false}
              isAnimationActive={false}
            />
          )}
        </LineChart>
      </ResponsiveContainer>
      {points.length >= 2 && (
        <p style={{ fontSize: 11, color: "#64748b", marginTop: 4 }}>
          Min : <strong>{minPrice.toFixed(2)} {sym}</strong> · {points.length} relevés
        </p>
      )}
      {anomalyCount > 0 && (
        <p className="chart-anomaly" title="Prix très éloigné de l'historique : erreur de prix ou promotion inhabituelle">
          <span className="chart-anomaly__dot" /> {anomalyCount} prix anormal{anomalyCount > 1 ? "aux" : ""}
        </p>
      )}

      {/* US24 — résumé de la prévision */}
      {forecast && target && forecast.method !== "NAIVE" && (
        <div className={`forecast forecast--${forecast.trend.toLowerCase()}`}>
          <div>
            Prévision J+{forecast.horizon} : <strong>{fmt(target.price)}</strong>{" "}
            ({forecast.expectedChangePct > 0 ? "+" : ""}{forecast.expectedChangePct.toFixed(1)} %) ·{" "}
            {TREND_LABEL[forecast.trend]}
          </div>
          <div className="forecast__meta" title={`Intervalle à 80 % : ${fmt(target.lower)} – ${fmt(target.upper)}`}>
            Prévision naïve : {fmt(forecast.naive)} · {forecast.method}
          </div>
        </div>
      )}
      {forecast && forecast.method === "NAIVE" && (
        <p className="forecast__meta" style={{ marginTop: 4 }}>
          Prévision : prix supposé stable à {fmt(forecast.naive)} ({forecast.reason}).
        </p>
      )}
      {!forecast && forecastError && <p className="forecast__meta" style={{ marginTop: 4 }}>{forecastError}</p>}
    </div>
  );
}
