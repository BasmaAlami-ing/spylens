import { useCallback, useEffect, useState } from "react";
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { ArrowDownRight, ArrowUpRight, Bell, Boxes, ImageOff, Minus, PieChart, RefreshCw, Activity, Store } from "lucide-react";
import { apiGet, UnauthorizedError } from "../api";
import KpiCard from "../components/KpiCard";
import { EVENT_LABELS, EVENT_TONE, formatDateTime, formatPrice, periodDelta, plural, shortDay } from "../format";
import { routeHref } from "../route";
import { useChartColors } from "../theme";

// ---------------------------------------------------------------------------
// US26 — Vue d'ensemble : indicateurs, activité des concurrents, derniers changements
// ---------------------------------------------------------------------------

interface RecentChange {
  productId: number;
  productTitle: string;
  storeDomain: string;
  image: string | null;
  type: string;
  oldValue: number | null;
  newValue: number | null;
  occurredAt: string;
}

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
  green: "var(--success)", red: "var(--danger)", amber: "var(--warning)", blue: "var(--accent)", gray: "var(--faint)",
};

interface Props {
  token: string;
  onUnauthorized: () => void;
}

export default function Overview({ token, onUnauthorized }: Props) {
  const colors = useChartColors();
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
        <KpiCard label="Produits suivis" icon={Boxes} tone="blue" value={data?.followedProducts ?? null}
                 hint={data && (data.followedAdded > 0
                   ? <><span className="delta delta--down">+{data.followedAdded}</span> sur {days} jours</>
                   : "aucun ajout sur la période")} />
        <KpiCard label={`Changements (${days} j)`} icon={Activity} tone="violet" value={data?.changes ?? null}
                 spark={data?.activity.map((d) => d.changes)}
                 hint={delta && <><span className={`delta delta--${delta.dir === "flat" ? "flat" : "info"}`}>
                   <DeltaIcon className="icon" size={13} aria-hidden />{delta.text}</span> vs {days} j précédents</>} />
        <KpiCard label="Alertes actives" icon={Bell} tone="amber" value={data?.activeAlerts ?? null}
                 hint="envoyées par email automatiquement" />
        <KpiCard label="Boutiques" icon={Store} tone="green" value={data?.stores ?? null} hint="concurrentes suivies" />
      </div>

      <p className={`loadtime${loadMs != null && loadMs > LOAD_BUDGET_MS ? " loadtime--slow" : ""}`} aria-live="polite">
        {loading && "Chargement…"}
        {!loading && loadMs != null && data && (
          <>Chargé en {loadMs.toLocaleString("fr-FR")} ms · données du {formatDateTime(data.generatedAt)}</>
        )}
      </p>

      <div className="grid-2">
        <section className="card">
          <div className="card__head">
            <h2 className="card__title"><Activity className="icon" size={17} aria-hidden /> Activité des concurrents</h2>
            <span className="card__sub">changements détectés par jour</span>
          </div>
          {data && (
            <div role="img" aria-label={`Changements par jour sur ${days} jours : ${data.changes} au total`}>
              <ResponsiveContainer width="100%" height={220}>
                <BarChart data={data.activity} margin={{ top: 8, right: 4, bottom: 0, left: -18 }}>
                  <CartesianGrid stroke={colors.grid} vertical={false} />
                  <XAxis dataKey="date" tickFormatter={shortDay} tick={{ fontSize: 11, fill: colors.axis }}
                         tickLine={false} axisLine={{ stroke: colors.grid }} minTickGap={16} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: colors.axis }} tickLine={false} axisLine={false} />
                  <Tooltip cursor={{ fill: colors.grid }}
                           labelFormatter={(d) => shortDay(String(d))}
                           formatter={(v) => [plural(Number(v), "changement"), ""]}
                           contentStyle={{ borderRadius: 8, border: `1px solid ${colors.tooltipBorder}`, background: colors.tooltipBg,
                                           color: colors.tooltipText, fontSize: 13 }} />
                  <Bar dataKey="changes" fill={colors.bar} radius={[4, 4, 0, 0]} maxBarSize={28} isAnimationActive={false} />
                </BarChart>
              </ResponsiveContainer>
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
            <table className="table">
              <thead>
                <tr>
                  <th>Produit</th>
                  <th>Changement</th>
                  <th className="num">Avant → après</th>
                  <th className="num hide-sm">Date</th>
                </tr>
              </thead>
              <tbody>
                {data.recentChanges.map((c, i) => (
                  <tr key={`${c.productId}-${c.occurredAt}-${i}`}>
                    <td>
                      <a className="product-cell link-row" href={routeHref("prices", { product: c.productId, days })}
                         title="Voir la courbe de prix">
                        {c.image
                          ? <img className="thumb" src={c.image} alt="" loading="lazy" />
                          : <span className="thumb thumb--empty" aria-hidden><ImageOff className="icon" size={16} /></span>}
                        <span className="product-cell__text">
                          <span className="product-cell__title">{c.productTitle}</span>
                          <span className="product-cell__store">{c.storeDomain}</span>
                        </span>
                      </a>
                    </td>
                    <td><span className={`chip chip--${EVENT_TONE[c.type] ?? "gray"}`}>{EVENT_LABELS[c.type] ?? c.type}</span></td>
                    <td className="num nowrap">
                      {c.oldValue != null || c.newValue != null
                        ? <><span className="muted">{formatPrice(c.oldValue)}</span> → <strong>{formatPrice(c.newValue)}</strong></>
                        : "—"}
                    </td>
                    <td className="num nowrap muted hide-sm">{formatDateTime(c.occurredAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
