import { useEffect, useState } from "react";

// ---------------------------------------------------------------------------
// US21 — Comparer le prix d'un produit entre plusieurs boutiques
// US22 — Score de similarité + corriger un appariement (rejeter / confirmer)
// ---------------------------------------------------------------------------

interface Row {
  productId: number;
  storeDomain: string;
  title: string;
  url: string;
  price: number | null;
  currency: string | null;
  inStock: boolean | null;
  collectedAt: string | null;
  reference: boolean;
  cheapest: boolean;
  currencyDiffers: boolean;
  matchScore: number;
  matchStatus: "REFERENCE" | "AUTO" | "CONFIRMED";
}

interface Comparison {
  productId: number;
  title: string;
  currency: string | null;
  mixedCurrencies: boolean;
  rows: Row[];
}

interface Match {
  productId: number;
  storeDomain: string;
  title: string;
  url: string;
  score: number;
  status: "AUTO" | "SUGGESTED" | "CONFIRMED" | "REJECTED";
  inComparison: boolean;
}

interface Props {
  apiBase: string;
  token: string;
  productId: number;
  onUnauthorized?: () => void;
}

function formatPrice(price: number | null, currency: string | null): string {
  if (price == null) return "—";
  const symbol = currency === "EUR" ? "€" : currency === "USD" ? "$" : currency ?? "";
  return `${price.toFixed(2)} ${symbol}`.trim();
}

const pct = (score: number) => `${Math.round(score * 100)} %`;   // espace insécable

export default function PriceComparison({ apiBase, token, productId, onUnauthorized }: Props) {
  const [data, setData] = useState<Comparison | null>(null);
  const [matches, setMatches] = useState<Match[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState<number | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const headers = { Authorization: `Bearer ${token}` };

  async function getJson<T>(path: string): Promise<T> {
    const res = await fetch(`${apiBase}${path}`, { headers });
    if (res.status === 401) {
      onUnauthorized?.();
      throw new Error("Session expirée, reconnectez-vous.");
    }
    if (!res.ok) {
      const body = await res.json().catch(() => ({}));
      throw new Error(body?.message ?? `Erreur ${res.status}`);
    }
    return res.json() as Promise<T>;
  }

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError("");
    Promise.all([
      getJson<Comparison>(`/products/${productId}/comparison`),
      getJson<Match[]>(`/products/${productId}/matches`),
    ])
      .then(([c, m]) => { if (!cancelled) { setData(c); setMatches(m); } })
      .catch((e: unknown) => {
        if (!cancelled) setError(e instanceof Error ? e.message : "Erreur inconnue");
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [apiBase, token, productId, reloadKey]);

  /** US22 — corriger un appariement : CONFIRMED, REJECTED ou null (annuler) */
  async function correct(otherId: number, status: "CONFIRMED" | "REJECTED" | null) {
    setBusy(otherId);
    setError("");
    try {
      const res = await fetch(`${apiBase}/products/${productId}/matches/${otherId}`, status
        ? { method: "PUT", headers: { ...headers, "Content-Type": "application/json" }, body: JSON.stringify({ status }) }
        : { method: "DELETE", headers });
      if (res.status === 401) onUnauthorized?.();
      if (!res.ok) throw new Error();
      setReloadKey((k) => k + 1);
    } catch {
      setError("Impossible d'enregistrer la correction. Réessayez.");
    } finally {
      setBusy(null);
    }
  }

  const otherCurrencies = data
    ? [...new Set(data.rows.filter((r) => r.currencyDiffers).map((r) => r.currency))].join(", ")
    : "";
  const suggestions = matches.filter((m) => m.status === "SUGGESTED");
  const rejected = matches.filter((m) => m.status === "REJECTED");

  return (
    <section className="cmp">
      <div className="alerts__header">
        <span className="alerts__title">Comparer</span>
        {data && data.rows.length > 1 && (
          <span className="alerts__count">{data.rows.length} boutiques</span>
        )}
      </div>

      {loading && !data && <div className="alerts__empty">Chargement…</div>}
      {error && <div className="error-box" style={{ marginBottom: 8 }}>⚠️ {error}</div>}

      {data && data.rows.length <= 1 && (
        <div className="alerts__empty">
          Ce produit n'a été trouvé que dans cette boutique. Ajoutez des boutiques concurrentes
          dans l'onglet <strong>Boutiques</strong> et suivez-y le même produit.
        </div>
      )}

      {data && data.rows.length > 1 && (
        <>
          <table className="cmp__table">
            <thead>
              <tr>
                <th>Boutique</th>
                <th className="cmp__num">Prix</th>
                <th>Stock</th>
                <th aria-label="Corriger" />
              </tr>
            </thead>
            <tbody>
              {data.rows.map((r) => (
                <tr key={r.productId} className={r.cheapest ? "cmp__row--best" : undefined}>
                  <td className="cmp__store">
                    <a href={r.url} target="_blank" rel="noreferrer" title={r.title}>{r.storeDomain}</a>
                    {r.reference && <span className="cmp__here">cette page</span>}
                    {r.matchStatus === "AUTO" && (
                      <span className="cmp__score" title={`Similarité du nom : « ${r.title} »`}>
                        similaire à {pct(r.matchScore)}
                      </span>
                    )}
                    {r.matchStatus === "CONFIRMED" && <span className="cmp__score cmp__score--ok">✓ confirmé</span>}
                  </td>
                  <td className="cmp__num">
                    <span className="cmp__price">{formatPrice(r.price, r.currency)}</span>
                    {r.cheapest && <span className="badge badge--green cmp__tag">Moins cher</span>}
                    {r.currencyDiffers && (
                      <span className="badge badge--amber cmp__tag" title="Devise différente : prix non comparé">
                        ⚠ {r.currency}
                      </span>
                    )}
                  </td>
                  <td>
                    {r.inStock === true && <span className="badge badge--green">En stock</span>}
                    {r.inStock === false && <span className="badge badge--red">Rupture</span>}
                    {r.inStock == null && <span className="badge badge--gray">—</span>}
                  </td>
                  <td className="cmp__act">
                    {!r.reference && (
                      <button
                        className="icon-btn"
                        disabled={busy === r.productId}
                        onClick={() => correct(r.productId, "REJECTED")}
                        title="Pas le même produit"
                        aria-label={`Pas le même produit : ${r.title} (${r.storeDomain})`}
                      >✕</button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          {data.mixedCurrencies && (
            <p className="cmp__note">
              ⚠ Devises différentes : les prix en {otherCurrencies} ne sont pas comparés
              aux prix en {data.currency} (pas de conversion).
            </p>
          )}
        </>
      )}

      {/* US22 — produits proches, sous le seuil d'appariement automatique */}
      {suggestions.length > 0 && (
        <div className="cmp__suggest">
          <div className="cmp__suggest-title">Produits similaires à vérifier</div>
          <ul className="alerts__list">
            {suggestions.map((m) => (
              <li key={m.productId} className="alert-row">
                <div className="alert-row__info">
                  <a className="alert-row__product store-link" href={m.url} target="_blank" rel="noreferrer" title={m.title}>
                    {m.title}
                  </a>
                  <div className="alert-row__meta">{m.storeDomain} · similaire à {pct(m.score)}</div>
                </div>
                <button
                  className="btn btn--success cmp__confirm"
                  disabled={busy === m.productId}
                  onClick={() => correct(m.productId, "CONFIRMED")}
                >✓ C'est le même</button>
              </li>
            ))}
          </ul>
        </div>
      )}

      {rejected.length > 0 && (
        <p className="cmp__rejected">
          {rejected.length} produit{rejected.length > 1 ? "s" : ""} écarté{rejected.length > 1 ? "s" : ""} :{" "}
          {rejected.map((m, i) => (
            <span key={m.productId}>
              {i > 0 && ", "}
              {m.storeDomain}{" "}
              <button className="link-btn" disabled={busy === m.productId} onClick={() => correct(m.productId, null)}>
                annuler
              </button>
            </span>
          ))}
        </p>
      )}
    </section>
  );
}
