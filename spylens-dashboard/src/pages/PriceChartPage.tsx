import { useEffect, useMemo, useState } from "react";
import { apiGet, UnauthorizedError } from "../api";
import { formatDateTime, formatPrice, plural } from "../format";
import { navigate, routeHref } from "../route";
import ProductSelect, { EmptyFollowed, useFollowedProducts } from "../components/ProductSelect";
import ExportButton from "../components/ExportButton";
import { ArrowRight, ImageOff } from "lucide-react";
import DemoPricePanel from "../components/DemoPricePanel";
import ProductAlertsCard from "../components/ProductAlertsCard";
import PredictionCard from "../components/PredictionCard";
import PriceCurve from "../components/PriceCurve";
import { chartEnd, DropProbability, Forecast, friendlyError, mergeForecast } from "../prediction";

// ---------------------------------------------------------------------------
// US27 — Courbe de prix par produit : période 7/30/90 j, baisses marquées
// + prédiction : prévision ARIMA sur 7 jours (US24) et probabilité de baisse XGBoost (US25)
// ---------------------------------------------------------------------------

interface ChartPoint { date: string; price: number; inStock: boolean | null; kind: "START" | "SNAPSHOT" | "NOW" }
interface Drop { date: string; oldPrice: number; newPrice: number; pct: number; latest: boolean }
interface Stats { current: number; min: number; max: number; changePct: number; dropCount: number }

interface PriceChart {
  productId: number;
  title: string;
  storeDomain: string;
  url: string;
  image: string | null;
  currency: string | null;
  days: number;
  from: string;
  to: string;
  points: ChartPoint[];
  drops: Drop[];
  stats: Stats | null;
}

const PERIODS = [7, 30, 90];

interface Props {
  token: string;
  email: string;
  params: URLSearchParams;
  onUnauthorized: () => void;
}

const signedPct = (v: number) => `${v > 0 ? "+" : ""}${v.toLocaleString("fr-FR", { maximumFractionDigits: 1 })} %`;

export default function PriceChartPage({ token, email, params, onUnauthorized }: Props) {
  const { products, error: listError } = useFollowedProducts(token, onUnauthorized);
  const [chart, setChart] = useState<PriceChart | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [reload, setReload] = useState(0);   // incrémenté après un changement simulé (mode démo)
  const [forecast, setForecast] = useState<Forecast | null>(null);
  const [drop, setDrop] = useState<DropProbability | null>(null);
  const [forecastError, setForecastError] = useState("");
  const [dropError, setDropError] = useState("");
  const [predLoading, setPredLoading] = useState(false);

  const days = PERIODS.includes(Number(params.get("days"))) ? Number(params.get("days")) : 30;
  const productId = Number(params.get("product")) || products?.[0]?.productId || null;

  // Courbe du produit sélectionné, rechargée à chaque changement de produit ou de période
  useEffect(() => {
    if (!productId) return;
    let cancelled = false;
    setLoading(true);
    setError("");
    apiGet<PriceChart>(`/dashboard/products/${productId}/price-chart?days=${days}`, token)
      .then((c) => { if (!cancelled) setChart(c); })
      .catch((e) => {
        if (cancelled) return;
        if (e instanceof UnauthorizedError) onUnauthorized();
        setError(e instanceof Error ? e.message : "Erreur inconnue");
        setChart(null);
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [productId, days, token, onUnauthorized, reload]);

  // Prédiction du produit (indépendante de la période) : les deux appels partent ensemble ;
  // si le moteur Python ne répond pas, la courbe reste affichée sans prévision.
  useEffect(() => {
    if (!productId) return;
    let cancelled = false;
    setPredLoading(true);
    setForecast(null);
    setDrop(null);
    setForecastError("");
    setDropError("");
    const why = (e: unknown) => friendlyError(e instanceof Error ? e.message : "erreur inconnue");
    Promise.allSettled([
      apiGet<Forecast>(`/products/${productId}/forecast`, token),
      apiGet<DropProbability>(`/products/${productId}/drop-probability`, token),
    ]).then(([f, d]) => {
      if (cancelled) return;
      if ([f, d].some((r) => r.status === "rejected" && r.reason instanceof UnauthorizedError)) {
        onUnauthorized();
        return;
      }
      if (f.status === "fulfilled") setForecast(f.value); else setForecastError(why(f.reason));
      if (d.status === "fulfilled") setDrop(d.value); else setDropError(why(d.reason));
    }).finally(() => { if (!cancelled) setPredLoading(false); });
    return () => { cancelled = true; };
  }, [productId, token, onUnauthorized, reload]);

  const now = chart ? new Date(chart.to).getTime() : 0;
  const history = useMemo(
    () => (chart?.points ?? []).map((p) => ({ t: new Date(p.date).getTime(), price: p.price })),
    [chart],
  );
  const shownForecast = forecast && forecast.productId === chart?.productId ? forecast : null;
  const rows = useMemo(
    () => mergeForecast(history, shownForecast, now, chart?.stats?.current ?? null),
    [history, shownForecast, now, chart],
  );
  const hasForecast = rows.some((r) => r.forecast != null);
  const drops = useMemo(
    () => (chart?.drops ?? []).map((d) => ({ t: new Date(d.date).getTime(), price: d.newPrice, pct: d.pct, latest: d.latest })),
    [chart],
  );
  const domain: [number, number] = chart
    ? [new Date(chart.from).getTime(), chartEnd(now, shownForecast)]
    : [0, 0];
  const cur = chart?.currency ?? "EUR";
  const select = (id: number, d = days) => navigate("prices", { product: id, days: d });

  // Produit demandé mais absent de la liste suivie : on l'ajoute pour pouvoir l'afficher
  const options = useMemo(() => {
    const list = products ?? [];
    if (chart && !list.some((p) => p.productId === chart.productId)) {
      return [...list, { productId: chart.productId, title: chart.title, storeDomain: chart.storeDomain }];
    }
    return list;
  }, [products, chart]);

  return (
    <div className="page">
      <header className="page__header">
        <div>
          <h1 className="page__title">Courbe de prix</h1>
          <p className="page__sub">L'évolution du prix d'un produit suivi et les baisses détectées.</p>
        </div>
        <div className="toolbar toolbar--wrap">
          <ProductSelect options={options} value={productId} onChange={(id) => select(id)} />
          {productId && (
            <ExportButton path={`/exports/prices.csv?productId=${productId}&days=${days}`} token={token}
                          fallbackName="spylens-prix.csv" onUnauthorized={onUnauthorized} label="CSV" />
          )}
          <div className="segmented" role="group" aria-label="Période">
            {PERIODS.map((p) => (
              <button key={p} className={`segmented__btn${p === days ? " segmented__btn--on" : ""}`}
                      aria-pressed={p === days} disabled={!productId} onClick={() => productId && select(productId, p)}>
                {p} j
              </button>
            ))}
          </div>
        </div>
      </header>

      {(error || listError) && <div className="alert alert--error">{error || listError}</div>}

      {products && products.length === 0 && !params.get("product") && <EmptyFollowed />}

      {chart && (
        <>
          <div className="stats" aria-busy={loading}>
            <Stat label="Prix actuel" value={chart.stats ? formatPrice(chart.stats.current, cur) : "—"} />
            <Stat label={`Plus bas (${days} j)`} value={chart.stats ? formatPrice(chart.stats.min, cur) : "—"} />
            <Stat label={`Plus haut (${days} j)`} value={chart.stats ? formatPrice(chart.stats.max, cur) : "—"} />
            <Stat
              label={`Variation (${days} j)`}
              value={chart.stats ? signedPct(chart.stats.changePct) : "—"}
              tone={!chart.stats ? undefined : chart.stats.changePct < 0 ? "down" : chart.stats.changePct > 0 ? "up" : undefined}
            />
          </div>

          <section className="card chart-card" aria-busy={loading}>
            <div className="chart-card__head">
              <h2 className="card__title chart-card__title">
                {chart.image
                  ? <img className="chart-card__img" src={chart.image} alt="" />
                  : <span className="chart-card__img thumb--empty" aria-hidden><ImageOff className="icon" size={18} /></span>}
                <span>{chart.title} <span className="muted">· {chart.storeDomain}</span></span>
              </h2>
              <span className="chart-card__links">
                {chart.drops.length > 0 && (
                  <span className="legend"><span className="legend__dot" /> baisse détectée</span>
                )}
                {hasForecast && (
                  <span className="legend"><span className="legend__dash" /> prévision à 7 jours</span>
                )}
                <a className="link-action" href={routeHref("compare", { product: chart.productId })}>Comparer les boutiques <ArrowRight className="icon" size={14} aria-hidden /></a>
              </span>
            </div>

            {history.length === 0 ? (
              <p className="empty">Pas encore de relevé de prix pour ce produit sur cette période.</p>
            ) : (
              <div className="chart" role="img"
                   aria-label={`Courbe de prix de ${chart.title} sur ${days} jours, ${plural(chart.drops.length, "baisse")}`}>
                <PriceCurve rows={rows} history={history} drops={drops} start={domain[0]} end={domain[1]} now={now}
                            current={chart.stats?.current ?? null} currency={cur} />
              </div>
            )}
          </section>

          <PredictionCard forecast={shownForecast} drop={drop && drop.productId === chart.productId ? drop : null}
                          forecastError={forecastError} dropError={dropError} loading={predLoading}
                          currency={cur} currentPrice={chart.stats?.current ?? null} />

          <ProductAlertsCard token={token} productId={chart.productId} email={email} onUnauthorized={onUnauthorized} />

          <DemoPricePanel token={token} productId={chart.productId} storeDomain={chart.storeDomain}
                          currentPrice={chart.stats?.current ?? null} currency={cur}
                          onChanged={() => setReload((n) => n + 1)} onUnauthorized={onUnauthorized} />

          <section className="card">
            <h2 className="card__title">Baisses détectées ({chart.drops.length})</h2>
            {chart.drops.length === 0 ? (
              <p className="empty">Aucune baisse de prix sur les {days} derniers jours.</p>
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr><th>Date</th><th className="num">Ancien prix</th><th className="num">Nouveau prix</th><th className="num">Baisse</th></tr>
                  </thead>
                  <tbody>
                    {[...chart.drops].reverse().map((d) => (
                      <tr key={d.date} className={d.latest ? "row--highlight" : undefined}>
                        <td className="nowrap">{formatDateTime(d.date)}{d.latest && <span className="chip chip--green" style={{ marginLeft: 8 }}>dernière</span>}</td>
                        <td className="num muted">{formatPrice(d.oldPrice, cur)}</td>
                        <td className="num strong">{formatPrice(d.newPrice, cur)}</td>
                        <td className="num down">{signedPct(d.pct)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}

function Stat({ label, value, tone }: { label: string; value: string; tone?: "up" | "down" }) {
  return (
    <div className="stat">
      <div className="stat__label">{label}</div>
      <div className={`stat__value${tone ? ` ${tone}` : ""}`}>{value}</div>
    </div>
  );
}
