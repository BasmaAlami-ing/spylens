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
}

function shortDate(iso: string): string {
  const d = new Date(iso);
  return `${d.getDate()}/${d.getMonth() + 1}`;
}

export default function PriceChart({ points, currency }: Props) {
  if (points.length === 0) {
    return (
      <p style={{ fontSize: 12, color: "#94a3b8", textAlign: "center", padding: "12px 0" }}>
        Pas encore d'historique de prix.
      </p>
    );
  }

  // Ordre chronologique
  const data = [...points]
    .reverse()
    .map((p) => ({ date: shortDate(p.date), price: p.price }));

  const prices = data.map((d) => d.price);
  const minPrice = Math.min(...prices);
  const lastDrop = data.findLastIndex(
    (d, i) => i > 0 && d.price < data[i - 1].price
  );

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
            formatter={(v: number) => [`${v.toFixed(2)} ${sym}`, "Prix"]}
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
            dot={false}
            activeDot={{ r: 4 }}
          />
        </LineChart>
      </ResponsiveContainer>
      {points.length >= 2 && (
        <p style={{ fontSize: 11, color: "#64748b", marginTop: 4 }}>
          Min : <strong>{minPrice.toFixed(2)} {sym}</strong> · {points.length} relevés
        </p>
      )}
    </div>
  );
}
