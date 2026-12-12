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

interface Props {
  points: PricePoint[];
  currency: string | null;
  /** US23 — dates (ISO) des relevés jugés anormaux */
  anomalies?: string[];
}

interface ChartPoint {
  date: string;
  price: number;
  anomaly: boolean;
}

function shortDate(iso: string): string {
  const d = new Date(iso);
  return `${d.getDate()}/${d.getMonth() + 1}`;
}

/** Point rouge sur les prix anormaux (US23), rien ailleurs. */
function AnomalyDot(props: { cx?: number; cy?: number; index?: number; payload?: ChartPoint }) {
  const { cx, cy, index, payload } = props;
  if (!payload?.anomaly || cx == null || cy == null) return <g key={`dot-${index}`} />;
  return <circle key={`dot-${index}`} cx={cx} cy={cy} r={4} fill="#ef4444" stroke="#ffffff" strokeWidth={1.5} />;
}

export default function PriceChart({ points, currency, anomalies = [] }: Props) {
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

  const prices = data.map((d) => d.price);
  const minPrice = Math.min(...prices);

  // Dernière baisse de prix (US13)
  let lastDrop = -1;
  for (let i = data.length - 1; i > 0; i--) {
    if (data[i].price < data[i - 1].price) { lastDrop = i; break; }
  }

  const anomalyCount = data.filter((d) => d.anomaly).length;
  const sym = currency === "EUR" ? "€" : currency === "USD" ? "$" : currency ?? "";

  return (
    <div style={{ marginTop: 12 }}>
      <div style={{ fontSize: 11, color: "#64748b", fontWeight: 600, marginBottom: 4 }}>
        HISTORIQUE DES PRIX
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
            formatter={(v) => [`${Number(v).toFixed(2)} ${sym}`, "Prix"]}
            labelFormatter={(l) => `Date : ${l}`}
            contentStyle={{ fontSize: 11, padding: "4px 8px" }}
          />
          {lastDrop >= 0 && (
            <ReferenceLine
              x={data[lastDrop].date}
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
    </div>
  );
}
