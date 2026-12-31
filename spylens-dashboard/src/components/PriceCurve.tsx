import { useMemo, useState } from "react";
import {
  Area, CartesianGrid, ComposedChart, Line, ReferenceDot, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from "recharts";
import { formatChange, formatDateTime, formatPrice, formatRoundPrice } from "../format";
import { ChartRow } from "../prediction";
import {
  currentLabelSide, DropPoint, forecastLift, placeDropLabels, PricePoint, priceScale, roundedStepAfter, Side, timeTicks,
} from "../priceCurve";
import { useChartColors } from "../theme";

// ---------------------------------------------------------------------------
// Courbe de prix « aire douce » : paliers arrondis sur une zone remplie, baisses marquées d'un point,
// prix actuel étiqueté et prévision en pointillés avec son intervalle à 80 %.
// ---------------------------------------------------------------------------

const AXIS_WIDTH = 72;
const PILL_HEIGHT = 22;
const HEIGHT = 320;
const PLOT_HEIGHT = HEIGHT - 16 - 4 - 30;   // marges haute et basse, axe du temps
const curve = roundedStepAfter(7);

const shortDate = (t: number) => new Date(t).toLocaleDateString("fr-FR", { day: "2-digit", month: "2-digit" });
const pillWidth = (text: string) => Math.round(text.length * 6.8 + 18);

interface Props {
  rows: ChartRow[];
  history: PricePoint[];
  drops: DropPoint[];
  start: number;
  end: number;
  now: number;
  current: number | null;
  currency: string;
}

export default function PriceCurve({ rows, history, drops, start, end, now, current, currency }: Props) {
  const colors = useChartColors();
  const [chartWidth, setChartWidth] = useState(1000);

  const y = useMemo(() => priceScale(rows.flatMap((r) => [
    ...(r.price != null ? [r.price] : []),
    ...(r.forecast != null ? [r.forecast] : []),
    ...(r.band ?? []),
  ])), [rows]);

  // Largeur d'une étiquette convertie en durée, pour savoir si elle toucherait la courbe
  const plotWidth = Math.max(160, chartWidth - AXIS_WIDTH - 78);
  const labelSpan = (px: number) => ((end - start) * px) / plotWidth;
  const x = timeTicks(start, end, now, labelSpan(62), Math.min(7, Math.floor(plotWidth / 62)));
  const sides = placeDropLabels(drops, history, start, now, labelSpan(84), y.domain[1] - y.domain[0]);

  const last = rows[rows.length - 1];
  const hasForecast = last?.forecast != null && last.t > now;
  const currentText = current != null ? formatPrice(current, currency) : "";
  const currentSide = current != null
    ? currentLabelSide(history, now, current, labelSpan(pillWidth(currentText) + 14)) : "left";
  const lift = current != null && currentSide === "right"
    ? (forecastLift(rows.flatMap((r) => (r.forecast != null ? [{ t: r.t, price: r.forecast }] : [])), now, current,
      labelSpan(pillWidth(currentText) + 14)) * PLOT_HEIGHT) / (y.domain[1] - y.domain[0])
    : 0;
  // Place à droite pour le prix prévu, ou pour le prix actuel quand il n'y a pas de prévision
  const right = hasForecast || currentSide === "left" ? 78 : pillWidth(currentText) + 14;
  // Quand la dernière baisse vient d'avoir lieu, son point sert déjà de repère du prix actuel
  const justDropped = drops.some((d) => now - d.t < labelSpan(14));

  return (
    <ResponsiveContainer width="100%" height={HEIGHT} onResize={(w) => { if (w > 0) setChartWidth(w); }}>
      <ComposedChart data={rows} margin={{ top: 16, right, bottom: 4, left: 0 }}>
        <CartesianGrid stroke={colors.grid} vertical={false} />
        <XAxis dataKey="t" type="number" scale="time" domain={[start, end]} ticks={x} interval={0}
               tickFormatter={(t) => (t === now ? "aujourd'hui" : shortDate(Number(t)))}
               tick={{ fontSize: 12, fill: colors.axis }} tickMargin={8} tickLine={false} axisLine={false} />
        <YAxis domain={y.domain} ticks={y.ticks} tickFormatter={(v) => formatRoundPrice(Number(v), currency)}
               width={AXIS_WIDTH} tick={{ fontSize: 12, fill: colors.axis }} tickLine={false} axisLine={false} />
        <Tooltip
          isAnimationActive={false}
          cursor={{ stroke: colors.today, strokeDasharray: "3 4" }}
          labelFormatter={(t) => Number(t) > now
            ? `${shortDate(Number(t))} · prévision`
            : formatDateTime(new Date(Number(t)).toISOString())}
          formatter={(v, name) => Array.isArray(v)
            ? [`${formatPrice(Number(v[0]), currency)} – ${formatPrice(Number(v[1]), currency)}`, name]
            : [formatPrice(Number(v), currency), name]}
          contentStyle={{ borderRadius: 8, border: `1px solid ${colors.tooltipBorder}`, background: colors.tooltipBg, color: colors.tooltipText, fontSize: 13 }}
        />
        {hasForecast && (
          <Area dataKey="band" name="Intervalle à 80 %" type="monotone" stroke="none" fill={colors.forecast}
                fillOpacity={0.1} isAnimationActive={false} activeDot={false} />
        )}
        <Area dataKey="price" name="Prix" type={curve} stroke={colors.line} strokeWidth={2.5} strokeLinecap="round"
              fill={colors.line} fillOpacity={0.12} dot={false} activeDot={{ r: 5 }} isAnimationActive={false} />
        {hasForecast && (
          <Line type="monotone" dataKey="forecast" name="Prévision" stroke={colors.forecast} strokeWidth={3}
                strokeDasharray="0.1 7" strokeLinecap="round" dot={false} activeDot={{ r: 4 }}
                isAnimationActive={false} />
        )}
        {drops.map((d) => {
          const side = sides.get(d.t);
          return (
            <ReferenceDot key={d.t} x={d.t} y={d.price}
                          shape={(p: MarkPosition) => (
                            <Mark cx={p.cx} cy={p.cy} r={d.latest ? 6 : side ? 5 : 4} color={colors.drop} surface={colors.dotStroke} ink={colors.tooltipText}
                                  text={side ? formatChange(d.pct) : undefined} side={side} place="below" />
                          )} />
          );
        })}
        {current != null && (
          <ReferenceDot x={now} y={current}
                        shape={(p: MarkPosition) => (
                          <Mark cx={p.cx} cy={p.cy} r={justDropped ? 0 : 6} color={colors.line} surface={colors.dotStroke} ink={colors.tooltipText}
                                text={currentText} place="above" side={currentSide} lift={lift} />
                        )} />
        )}
        {hasForecast && (
          <ReferenceDot x={last.t} y={last.forecast!}
                        shape={(p: MarkPosition) => (
                          <text x={(p.cx ?? 0) + 10} y={(p.cy ?? 0) + 4} fontSize={12} fontWeight={600} fill={colors.tooltipText}>
                            ≈ {last.forecast! >= 100
                              ? formatRoundPrice(Math.round(last.forecast!), currency)
                              : formatPrice(last.forecast, currency)}
                          </text>
                        )} />
        )}
      </ComposedChart>
    </ResponsiveContainer>
  );
}

interface MarkPosition { cx?: number; cy?: number }

/** Un point de la courbe et, s'il y a la place, son étiquette arrondie sur fond opaque. */
function Mark({ cx = 0, cy = 0, r, color, surface, ink, text, side = "right", place, lift = 0 }: MarkPosition & {
  r: number; color: string; surface: string; ink: string; text?: string; side?: Side; place: "above" | "below"; lift?: number;
}) {
  const w = text ? pillWidth(text) : 0;
  const left = side === "right" ? cx + 9 : cx - 9 - w;
  const top = place === "below" ? cy + 7 : Math.max(0, cy - 7 - PILL_HEIGHT - lift);
  return (
    <g>
      {r > 0 && <circle cx={cx} cy={cy} r={r} fill={color} stroke={surface} strokeWidth={2} />}
      {text && (
        <>
          <rect x={left} y={top} width={w} height={PILL_HEIGHT} rx={PILL_HEIGHT / 2} fill={surface} stroke={color} />
          <text x={left + w / 2} y={top + PILL_HEIGHT / 2} dy="0.35em" textAnchor="middle" fontSize={12}
                fontWeight={600} fill={ink}>{text}</text>
        </>
      )}
    </g>
  );
}
