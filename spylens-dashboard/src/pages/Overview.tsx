import { useCallback, useEffect, useState } from "react";
import { apiGet, UnauthorizedError } from "../api";
import KpiCard from "../components/KpiCard";
import { EVENT_LABELS, EVENT_TONE, formatDateTime, formatPrice, plural } from "../format";
import { routeHref } from "../route";

// ---------------------------------------------------------------------------
// US26 — Vue d'ensemble : 4 indicateurs clés, chargés en moins de 3 secondes
// ---------------------------------------------------------------------------

interface RecentChange {
  productId: number;
  productTitle: string;
  storeDomain: string;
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
  generatedAt: string;
}

const PERIODS = [7, 30, 90];
const LOAD_BUDGET_MS = 3000;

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

  const breakdown = data
    ? Object.entries(data.changesByType).sort((a, b) => b[1] - a[1])
    : [];

  return (
    <div className="page">
      <header className="page__header">
        <div>
          <h1 className="page__title">Vue d'ensemble</h1>
          <p className="page__sub">La situation de votre veille concurrentielle en un coup d'œil.</p>
        </div>
        <div className="toolbar">
          <div className="segmented" role="group" aria-label="Période des changements">
            {PERIODS.map((p) => (
              <button key={p} className={`segmented__btn${p === days ? " segmented__btn--on" : ""}`}
                      aria-pressed={p === days} onClick={() => setDays(p)}>
                {p} j
              </button>
            ))}
          </div>
          <button className="btn btn--ghost" onClick={load} disabled={loading}>↻ Actualiser</button>
        </div>
      </header>

      {error && <div className="alert alert--error">{error}</div>}

      <div className="kpis" aria-busy={loading}>
        <KpiCard label="Produits suivis" icon="◎" tone="blue" value={data?.followedProducts ?? null} />
        <KpiCard
          label={`Changements (${days} j)`} icon="⇅" tone="violet" value={data?.changes ?? null}
          hint={breakdown.length > 0 && (
            <span className="chips">
              {breakdown.map(([type, n]) => (
                <span key={type} className={`chip chip--${EVENT_TONE[type] ?? "gray"}`}>
                  {EVENT_LABELS[type] ?? type} {n}
                </span>
              ))}
            </span>
          )}
        />
        <KpiCard label="Alertes actives" icon="🔔" tone="amber" value={data?.activeAlerts ?? null} />
        <KpiCard label="Boutiques" icon="⌂" tone="green" value={data?.stores ?? null} />
      </div>

      <p className={`loadtime${loadMs != null && loadMs > LOAD_BUDGET_MS ? " loadtime--slow" : ""}`} aria-live="polite">
        {loading && "Chargement…"}
        {!loading && loadMs != null && data && (
          <>Chargé en {loadMs.toLocaleString("fr-FR")} ms · données du {formatDateTime(data.generatedAt)}</>
        )}
      </p>

      <section className="card">
        <h2 className="card__title">Derniers changements</h2>
        {data && data.recentChanges.length === 0 && (
          <p className="empty">Aucun changement sur vos produits suivis ces {plural(days, "dernier jour", "derniers jours")}.</p>
        )}
        {data && data.recentChanges.length > 0 && (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Produit</th>
                  <th>Boutique</th>
                  <th>Changement</th>
                  <th className="num">Avant → après</th>
                </tr>
              </thead>
              <tbody>
                {data.recentChanges.map((c, i) => (
                  <tr key={`${c.productId}-${c.occurredAt}-${i}`}>
                    <td className="nowrap muted">{formatDateTime(c.occurredAt)}</td>
                    <td className="strong">
                      <a className="link-row" href={routeHref("prices", { product: c.productId, days })}
                         title="Voir la courbe de prix">{c.productTitle}</a>
                    </td>
                    <td className="muted">{c.storeDomain}</td>
                    <td><span className={`chip chip--${EVENT_TONE[c.type] ?? "gray"}`}>{EVENT_LABELS[c.type] ?? c.type}</span></td>
                    <td className="num nowrap">
                      {c.oldValue != null || c.newValue != null
                        ? <>{formatPrice(c.oldValue)} → <strong>{formatPrice(c.newValue)}</strong></>
                        : "—"}
                    </td>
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
