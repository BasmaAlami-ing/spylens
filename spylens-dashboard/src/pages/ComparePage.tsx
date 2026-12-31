import { useEffect, useMemo, useState } from "react";
import { AlertTriangle, ArrowRight } from "lucide-react";
import { apiGet, UnauthorizedError } from "../api";
import { Comparison, SortDir, sortRows, summarize } from "../comparison";
import ProductSelect, { EmptyFollowed, useFollowedProducts } from "../components/ProductSelect";
import { formatDateTime, formatPrice, plural } from "../format";
import { navigate, routeHref } from "../route";

// ---------------------------------------------------------------------------
// US28 — Tableau comparatif : boutique, prix, stock ; tri par prix ; pastilles de stock
// (données : GET /products/{id}/comparison, US21 + appariements US22)
// ---------------------------------------------------------------------------

interface Props {
  token: string;
  params: URLSearchParams;
  onUnauthorized: () => void;
}

export default function ComparePage({ token, params, onUnauthorized }: Props) {
  const { products, error: listError } = useFollowedProducts(token, onUnauthorized);
  const [data, setData] = useState<Comparison | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const dir: SortDir = params.get("sort") === "desc" ? "desc" : "asc";
  const productId = Number(params.get("product")) || products?.[0]?.productId || null;
  const go = (id: number, d: SortDir = dir) => navigate("compare", { product: id, sort: d === "desc" ? "desc" : undefined });

  useEffect(() => {
    if (!productId) return;
    let cancelled = false;
    setLoading(true);
    setError("");
    apiGet<Comparison>(`/products/${productId}/comparison`, token)
      .then((c) => { if (!cancelled) setData(c); })
      .catch((e) => {
        if (cancelled) return;
        if (e instanceof UnauthorizedError) onUnauthorized();
        setError(e instanceof Error ? e.message : "Erreur inconnue");
        setData(null);
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [productId, token, onUnauthorized]);

  const rows = useMemo(() => (data ? sortRows(data.rows, dir) : []), [data, dir]);
  const summary = useMemo(() => (data ? summarize(data.rows) : null), [data]);
  const cur = data?.currency ?? "EUR";

  const options = useMemo(() => {
    const list = products ?? [];
    if (data && !list.some((p) => p.productId === data.productId)) {
      const ref = data.rows.find((r) => r.reference);
      return [...list, { productId: data.productId, title: data.title, storeDomain: ref?.storeDomain ?? "" }];
    }
    return list;
  }, [products, data]);

  return (
    <div className="page">
      <header className="page__header">
        <div>
          <h1 className="page__title">Comparatif</h1>
          <p className="page__sub">Le même produit dans vos boutiques concurrentes : prix et stock côte à côte.</p>
        </div>
        <div className="toolbar toolbar--wrap">
          <ProductSelect options={options} value={productId} onChange={(id) => go(id)} />
        </div>
      </header>

      {(error || listError) && <div className="alert alert--error">{error || listError}</div>}
      {products && products.length === 0 && !params.get("product") && <EmptyFollowed />}

      {data && summary && summary.stores > 1 && (
        <div className="stats" aria-busy={loading}>
          <Stat label="Prix le plus bas" value={formatPrice(summary.min, cur)} main />
          <Stat label="Prix le plus haut" value={formatPrice(summary.max, cur)} />
          <Stat label={`Écart${summary.spread ? ` (${summary.spreadPct} %)` : ""}`} value={formatPrice(summary.spread, cur)} />
          <Stat label="Boutiques en stock" value={`${summary.inStock} sur ${summary.stores}`} />
        </div>
      )}

      {data && summary && (
        <section className="card" aria-busy={loading}>
          <div className="chart-card__head">
            <h2 className="card__title chart-card__title"><span>{data.title} <span className="muted">· {plural(summary.stores, "boutique")}</span></span></h2>
            <a className="link-action" href={routeHref("prices", { product: data.productId })}>Voir la courbe de prix <ArrowRight className="icon" size={14} aria-hidden /></a>
          </div>

          {rows.length <= 1 && (
            <p className="empty">
              Ce produit n'a été trouvé que dans une boutique. Ajoutez des boutiques concurrentes depuis l'onglet
              <strong> Boutiques</strong> de l'extension et suivez-y le même produit.
            </p>
          )}

          {rows.length > 1 && (
            <div className="table-wrap">
              <table className="table compare">
                <thead>
                  <tr>
                    <th scope="col">Boutique</th>
                    <th scope="col" className="num" aria-sort={dir === "asc" ? "ascending" : "descending"}>
                      <button className="sort" onClick={() => productId && go(productId, dir === "asc" ? "desc" : "asc")}
                              title={dir === "asc" ? "Trier du plus cher au moins cher" : "Trier du moins cher au plus cher"}>
                        Prix <span aria-hidden>{dir === "asc" ? "↑" : "↓"}</span>
                      </button>
                    </th>
                    <th scope="col">Stock</th>
                    <th scope="col" className="hide-sm">Dernier relevé</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((r) => (
                    <tr key={r.productId} className={r.cheapest ? "row--highlight" : undefined}>
                      <td>
                        <a className="link-row strong" href={r.url} target="_blank" rel="noreferrer" title={r.title}>
                          {r.storeDomain}
                        </a>
                        <div className="compare__meta">
                          {r.reference ? "produit sélectionné"
                            : r.matchStatus === "CONFIRMED" ? "appariement confirmé"
                            : `similaire à ${Math.round(r.matchScore * 100)} %`}
                        </div>
                      </td>
                      <td className="num nowrap">
                        <span className="compare__price">{formatPrice(r.price, r.currency ?? cur)}</span>
                        {r.cheapest && <span className="chip chip--green compare__tag">Moins cher</span>}
                        {r.currencyDiffers && (
                          <span className="chip chip--amber compare__tag" title="Autre devise : prix non comparé"><AlertTriangle className="icon" size={12} aria-hidden /> {r.currency}</span>
                        )}
                      </td>
                      <td><StockPill inStock={r.inStock} /></td>
                      <td className="muted nowrap hide-sm">{r.collectedAt ? formatDateTime(r.collectedAt) : "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {data.mixedCurrencies && (
            <p className="compare__note">
              <AlertTriangle className="icon" size={13} aria-hidden style={{ verticalAlign: -2 }} /> Certaines boutiques affichent une autre devise : leurs prix ne sont pas comparés (pas de conversion).
            </p>
          )}
        </section>
      )}
    </div>
  );
}

function Stat({ label, value, main }: { label: string; value: string; main?: boolean }) {
  return (
    <div className="stat">
      <div className="stat__label">{label}</div>
      <div className={`stat__value${main ? " compare__best" : ""}`}>{value}</div>
    </div>
  );
}

function StockPill({ inStock }: { inStock: boolean | null }) {
  if (inStock === true) return <span className="pill pill--in">En stock</span>;
  if (inStock === false) return <span className="pill pill--out">Rupture</span>;
  return <span className="pill pill--unknown">Inconnu</span>;
}
