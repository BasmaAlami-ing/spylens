import { useCallback, useEffect, useState } from "react";
import { Area, AreaChart, CartesianGrid, ReferenceDot, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Activity, ArrowDownRight, ArrowUpRight, Bell, Boxes, Eye, ImageOff, Minus, PieChart, RefreshCw, Store } from "lucide-react";
import { apiGet, UnauthorizedError } from "../api";
import KpiCard from "../components/KpiCard";
import { EVENT_LABELS, EVENT_TONE, formatDateTime, formatPrice, periodDelta, plural, shortDay } from "../format";
import { changeBadge, reasonFor, RecentChange, topChanges } from "../highlights";
import { routeHref } from "../route";
import { useChartColors } from "../theme";

// ---------------------------------------------------------------------------
// US26 — Vue d'ensemble : indicateurs, activité des concurrents, « À voir en premier », derniers changements
// ---------------------------------------------------------------------------

interface Summary {
  periodDays: number;
  followedProducts: number;
  changes: number;
  changesByType: Record<string, number>;
  activeAlerts: number;
  stores: number;
  recentChanges: RecentChange[];
  previousChanges: number;
  followedAdded: number;
  activity: { date: string; changes: number }[];
  generatedAt: string;
}

const PERIODS = [7, 30, 90];
const LOAD_BUDGET_MS = 3000;
const TONE_COLOR: Record<string, string> = {
  green: "var(--success)", red: "var(--danger)", amber: "var(--warning)", blue: "var(--info)", gray: "var(--faint)",
};

interface Props {
  token: string;
  onUnauthorized: () => void;
}

export default function Overview({ token, onUnauthorized }: Props) {
  const [days, setDays] = useState(7);
  const [data, setData] = useState<Summary | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [loadMs, setLoadMs] = useState<number | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    const start = performance.now();
    try {
      const summary = await apiGet<Summary>(`/dashboard/summary?days=${days}`, token);
      setData(summary);
      setLoadMs(Math.round(performance.now() - start));
    } catch (e) {
      if (e instanceof UnauthorizedError) onUnauthorized();
      setError(e instanceof Error ? e.message : "Erreur inconnue");
    } finally {
      setLoading(false);
    }
  }, [days, token, onUnauthorized]);

  useEffect(() => { load(); }, [load]);

  const breakdown = data ? Object.entries(data.changesByType).sort((a, b) => b[1] - a[1]) : [];
  const maxType = Math.max(1, ...breakdown.map(([, n]) => n));
  const delta = data ? periodDelta(data.changes, data.previousChanges ?? 0) : null;
  const highlights = data ? topChanges(data.recentChanges) : [];
  const longerPeriod = PERIODS.find((p) => p > days);
  const DeltaIcon = delta?.dir === "up" ? ArrowUpRight : delta?.dir === "down" ? ArrowDownRight : Minus;

  return (
    <div className="page">
      <header className="page__header">
        <div>
          <h1 className="page__title">Vue d'ensemble</h1>
          <p className="page__sub">La situation de votre veille concurrentielle en un coup d'œil.</p>
        </div>
        <div className="toolbar">
          <div className="segmented" role="group" aria-label="Période">
            {PERIODS.map((p) => (
              <button key={p} className={`segmented__btn${p === days ? " segmented__btn--on" : ""}`}
                      aria-pressed={p === days} onClick={() => setDays(p)}>
                {p} j
              </button>
            ))}
          </div>
          <button className="btn btn--ghost" onClick={load} disabled={loading}>
            <RefreshCw className="icon" size={15} aria-hidden /> Actualiser
          </button>
        </div>
      </header>

      {error && <div className="alert alert--error">{error}</div>}

      <div className="kpis" aria-busy={loading}>
        <KpiCard label="Produits suivis" icon={Boxes} value={data?.followedProducts ?? null}
                 hint={data && (data.followedAdded > 0
                   ? <><span className="delta delta--down">+{data.followedAdded}</span> sur {days} jours</>
                   : "aucun ajout sur la période")} />
        <KpiCard main label={`Changements (${days} j)`} icon={Activity} value={data?.changes ?? null}
                 hint={delta && <><span className={`delta delta--${delta.dir === "flat" ? "flat" : "info"}`}>
                   <DeltaIcon className="icon" size={13} aria-hidden />{delta.text}</span> vs {days} j précédents</>} />
        <KpiCard label="Alertes actives" icon={Bell} value={data?.activeAlerts ?? null}
                 hint="envoyées par email automatiquement" />
        <KpiCard label="Boutiques" icon={Store} value={data?.stores ?? null} hint="concurrentes suivies" />
      </div>

      <div className="grid-2">
        <section className="card hero">
          <div className="card__head">
            <h2 className="card__title"><Activity className="icon" size={17} aria-hidden /> Activité des concurrents</h2>
            <span className="card__sub">changements détectés par jour</span>
          </div>
          {data && data.changes > 0 && (
            <div className="hero__chart" role="img" aria-label={activityLabel(data)}>
              <ActivityCurve activity={data.activity} />
            </div>
          )}
          {data && data.changes === 0 && (
            <div className="hero__empty">
              <span><strong>Aucun changement ces {days} derniers jours</strong>Vos concurrents n'ont rien modifié sur vos produits suivis.</span>
              {longerPeriod && (
                <button className="btn btn--ghost" onClick={() => setDays(longerPeriod)}>Voir les {longerPeriod} derniers jours</button>
              )}
            </div>
          )}
        </section>

        <section className="card">
          <div className="card__head">
            <h2 className="card__title"><Eye className="icon" size={17} aria-hidden /> À voir en premier</h2>
            <span className="card__sub">parmi les récents</span>
          </div>
          {data && highlights.length === 0 && <p className="empty">Rien d'urgent sur la période.</p>}
          <ul className="focus">
            {highlights.map((c) => (
              <li key={c.productId} className="focus__item">
                <a className="focus__link" href={routeHref("prices", { product: c.productId, days })} title={c.productTitle}>
                  <Thumb image={c.image} />
                  <span>
                    <span className="focus__title">{c.productTitle}</span>
                    <span className="focus__why">{reasonFor(c)}</span>
                  </span>
                  <span className="focus__side">
                    <span className={`chip chip--${EVENT_TONE[c.type] ?? "gray"}`}>{changeBadge(c)}</span>
                    {c.newValue != null && <span className="focus__price">{formatPrice(c.newValue)}</span>}
                  </span>
                </a>
              </li>
            ))}
          </ul>
        </section>
      </div>

      <div className="grid-2 grid-2--top">
        <section className="card">
          <div className="card__head">
            <h2 className="card__title">Derniers changements</h2>
            <span className="card__sub">sur vos produits suivis</span>
          </div>
          {data && data.recentChanges.length === 0 && (
            <p className="empty">Aucun changement sur vos produits suivis ces {plural(days, "dernier jour", "derniers jours")}.</p>
          )}
          {data && data.recentChanges.length > 0 && (
            <div className="table-wrap">
              <table className="table changes">
                <thead>
                  <tr>
                    <th>Produit</th>
                    <th>Changement</th>
                    <th className="num">Avant → après</th>
                  </tr>
                </thead>
                <tbody>
                  {data.recentChanges.map((c, i) => (
                    <tr key={`${c.productId}-${c.occurredAt}-${i}`}>
                      <td>
                        <a className="product-cell link-row" href={routeHref("prices", { product: c.productId, days })}
                           title="Voir la courbe de prix">
                          <Thumb image={c.image} />
                          <span className="product-cell__text">
                            <span className="product-cell__title">{c.productTitle}</span>
                            <span className="product-cell__store">{c.storeDomain}</span>
                          </span>
                        </a>
                      </td>
                      <td>
                        <span className={`chip chip--${EVENT_TONE[c.type] ?? "gray"}`}>{EVENT_LABELS[c.type] ?? c.type}</span>
                        <div className="change__date">{formatDateTime(c.occurredAt)}</div>
                      </td>
                      <td className="num nowrap">
                        {c.oldValue != null || c.newValue != null
                          ? <><span className="muted">{formatPrice(c.oldValue)}</span> → <strong>{formatPrice(c.newValue)}</strong></>
                          : "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card">
          <div className="card__head">
            <h2 className="card__title"><PieChart className="icon" size={17} aria-hidden /> Répartition</h2>
            <span className="card__sub">{days} derniers jours</span>
          </div>
          {data && breakdown.length === 0 && <p className="empty">Aucun changement sur la période.</p>}
          <ul className="breakdown">
            {breakdown.map(([type, n]) => (
              <li key={type} className="breakdown__row">
                <span>{EVENT_LABELS[type] ?? type}</span>
                <span className="breakdown__count">{n}</span>
                <span className="breakdown__bar" aria-hidden>
                  <span style={{ width: `${(n / maxType) * 100}%`, ["--bar" as string]: TONE_COLOR[EVENT_TONE[type] ?? "gray"] }} />
                </span>
              </li>
            ))}
          </ul>
        </section>
      </div>

      <p className={`loadtime${loadMs != null && loadMs > LOAD_BUDGET_MS ? " loadtime--slow" : ""}`} aria-live="polite">
        {loading && "Chargement…"}
        {!loading && loadMs != null && data && (
          <>Chargé en {loadMs.toLocaleString("fr-FR")} ms · données du {formatDateTime(data.generatedAt)}</>
        )}
      </p>
    </div>
  );
}

function Thumb({ image }: { image: string | null }) {
  return image
    ? <img className="thumb" src={image} alt="" loading="lazy" />
    : <span className="thumb thumb--empty" aria-hidden><ImageOff className="icon" size={16} /></span>;
}

type Activity = Summary["activity"];
/** Jour le plus actif (le plus récent en cas d'égalité). */
const busiest = (activity: Activity) => activity.reduce((best, d) => (d.changes >= best.changes ? d : best));

function activityLabel({ activity, changes }: Summary): string {
  const top = busiest(activity);
  return `${plural(changes, "changement")} en ${activity.length} jours ; jour le plus actif : ${shortDay(top.date)} (${top.changes})`;
}

/** Grande courbe du nombre de changements par jour, avec le jour le plus actif étiqueté. */
function ActivityCurve({ activity }: { activity: Activity }) {
  const colors = useChartColors();
  const top = busiest(activity);
  const at = activity.indexOf(top);
  const anchor = at === 0 ? "start" : at === activity.length - 1 ? "end" : "middle";
  return (
    <ResponsiveContainer width="100%" height="100%" minHeight={220}>
      <AreaChart data={activity} margin={{ top: 30, right: 14, bottom: 0, left: -18 }}>
        <CartesianGrid stroke={colors.grid} vertical={false} />
        <XAxis dataKey="date" tickFormatter={shortDay} tick={{ fontSize: 12, fill: colors.axis }} tickMargin={8}
               tickLine={false} axisLine={{ stroke: colors.grid }} minTickGap={24} />
        <YAxis allowDecimals={false} tick={{ fontSize: 12, fill: colors.axis }} tickLine={false} axisLine={false} />
        <Tooltip isAnimationActive={false} cursor={{ stroke: colors.today, strokeDasharray: "3 4" }}
                 labelFormatter={(d) => shortDay(String(d))}
                 formatter={(v) => [plural(Number(v), "changement"), ""]} separator=""
                 contentStyle={{ borderRadius: 8, border: `1px solid ${colors.tooltipBorder}`, background: colors.tooltipBg,
                                 color: colors.tooltipText, fontSize: 13 }}
                 itemStyle={{ color: colors.tooltipText }} />
        <Area dataKey="changes" type="monotone" stroke={colors.line} strokeWidth={2.5} fill={colors.bar} fillOpacity={0.16}
              dot={activity.length <= 7 ? { r: 3.5, fill: colors.line, stroke: colors.dotStroke, strokeWidth: 1.5, fillOpacity: 1 } : false}
              activeDot={{ r: 5 }} isAnimationActive={false} />
        <ReferenceDot x={top.date} y={top.changes} shape={({ cx = 0, cy = 0 }: { cx?: number; cy?: number }) => (
          <g>
            <circle cx={cx} cy={cy} r={6} fill={colors.line} stroke={colors.dotStroke} strokeWidth={2} />
            <text x={cx} y={cy - 14} textAnchor={anchor} fontSize={12} fontWeight={600} fill={colors.tooltipText}>
              {plural(top.changes, "changement")}
            </text>
          </g>
        )} />
      </AreaChart>
    </ResponsiveContainer>
  );
}
