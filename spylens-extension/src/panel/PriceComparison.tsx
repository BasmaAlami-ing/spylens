import { useEffect, useState } from "react";

// ---------------------------------------------------------------------------
// US21 — Comparer le prix d'un produit entre plusieurs boutiques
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
}

interface Comparison {
  productId: number;
  title: string;
  currency: string | null;
  mixedCurrencies: boolean;
  rows: Row[];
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

export default function PriceComparison({ apiBase, token, productId, onUnauthorized }: Props) {
  const [data, setData] = useState<Comparison | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError("");
    fetch(`${apiBase}/products/${productId}/comparison`, {
      headers: { Authorization: `Bearer ${token}` },
    })
      .then(async (res) => {
        if (res.status === 401) {
          onUnauthorized?.();
          throw new Error("Session expirée, reconnectez-vous.");
        }
        if (!res.ok) {
          const body = await res.json().catch(() => ({}));
          throw new Error(body?.message ?? `Erreur ${res.status}`);
        }
        return (await res.json()) as Comparison;
      })
      .then((d) => { if (!cancelled) setData(d); })
      .catch((e: unknown) => {
        if (!cancelled) setError(e instanceof Error ? e.message : "Erreur inconnue");
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [apiBase, token, productId]);

  const otherCurrencies = data
    ? [...new Set(data.rows.filter((r) => r.currencyDiffers).map((r) => r.currency))].join(", ")
    : "";

  return (
    <section className="cmp">
      <div className="alerts__header">
        <span className="alerts__title">Comparer</span>
        {data && data.rows.length > 1 && (
          <span className="alerts__count">{data.rows.length} boutiques</span>
        )}
      </div>

      {loading && <div className="alerts__empty">Chargement…</div>}
      {error && <div className="error-box">⚠️ {error}</div>}

      {!loading && data && data.rows.length <= 1 && (
        <div className="alerts__empty">
          Ce produit n'a été trouvé que dans cette boutique. Ajoutez des boutiques concurrentes
          dans l'onglet <strong>Boutiques</strong> et suivez-y le même produit.
        </div>
      )}

      {!loading && data && data.rows.length > 1 && (
        <>
          <table className="cmp__table">
            <thead>
              <tr>
                <th>Boutique</th>
                <th className="cmp__num">Prix</th>
                <th>Stock</th>
              </tr>
            </thead>
            <tbody>
              {data.rows.map((r) => (
                <tr key={r.productId} className={r.cheapest ? "cmp__row--best" : undefined}>
                  <td className="cmp__store">
                    <a href={r.url} target="_blank" rel="noreferrer" title={r.title}>{r.storeDomain}</a>
                    {r.reference && <span className="cmp__here">cette page</span>}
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
    </section>
  );
}
