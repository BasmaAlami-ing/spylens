import { FormEvent, useEffect, useState } from "react";

// ---------------------------------------------------------------------------
// US20 — Ajouter une boutique concurrente et voir la liste
// ---------------------------------------------------------------------------

interface StoreItem {
  id: number;
  domain: string;
  url: string;
  platform: "SHOPIFY" | "GENERIC" | string;
  addedAt: string;
}

interface Props {
  apiBase: string;
  token: string;
  currentUrl: string;
  onUnauthorized?: () => void;
}

/** "https://www.shop.com/products/x" → "https://www.shop.com" (vide si pas http/https) */
function originOf(url: string): string {
  try {
    const u = new URL(url);
    return u.protocol === "http:" || u.protocol === "https:" ? u.origin : "";
  } catch {
    return "";
  }
}

function formatDate(iso: string): string {
  const d = new Date(iso);
  return isNaN(d.getTime()) ? "" : d.toLocaleDateString("fr-FR");
}

export default function StoresPanel({ apiBase, token, currentUrl, onUnauthorized }: Props) {
  const [stores, setStores] = useState<StoreItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [input, setInput] = useState(originOf(currentUrl));
  const [touched, setTouched] = useState(false);
  const [adding, setAdding] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  // Pré-remplit le champ avec le site de l'onglet ouvert (tant que l'utilisateur n'a pas tapé)
  useEffect(() => {
    if (!touched) setInput(originOf(currentUrl));
  }, [currentUrl, touched]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    fetch(`${apiBase}/stores`, { headers: { Authorization: `Bearer ${token}` } })
      .then(async (res) => {
        if (res.status === 401) {
          onUnauthorized?.();
          throw new Error("Session expirée, reconnectez-vous.");
        }
        if (!res.ok) throw new Error(`Erreur ${res.status}`);
        return (await res.json()) as StoreItem[];
      })
      .then((data) => { if (!cancelled) setStores(data); })
      .catch((e: unknown) => {
        if (!cancelled) setError(e instanceof Error ? e.message : "Erreur inconnue");
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [apiBase, token]);

  async function handleAdd(e: FormEvent) {
    e.preventDefault();
    if (!input.trim()) return;
    setAdding(true);
    setError("");
    setSuccess("");
    try {
      const res = await fetch(`${apiBase}/stores`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
        body: JSON.stringify({ url: input.trim() }),
      });
      if (res.status === 401) {
        onUnauthorized?.();
        throw new Error("Session expirée, reconnectez-vous.");
      }
      const body = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(body?.message ?? `Erreur ${res.status}`);

      const added = body as StoreItem;
      setStores((list) => [added, ...list.filter((s) => s.id !== added.id)]);
      setSuccess(`Boutique ajoutée : ${added.domain}`);
      setTouched(false);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Erreur inconnue");
    } finally {
      setAdding(false);
    }
  }

  async function handleRemove(store: StoreItem) {
    setError("");
    setSuccess("");
    const before = stores;
    setStores((list) => list.filter((s) => s.id !== store.id));
    try {
      const res = await fetch(`${apiBase}/stores/${store.id}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${token}` },
      });
      if (res.status === 401) onUnauthorized?.();
      if (!res.ok && res.status !== 404) throw new Error();
    } catch {
      setStores(before);
      setError(`Impossible de retirer ${store.domain}. Réessayez.`);
    }
  }

  return (
    <section>
      <form className="store-form" onSubmit={handleAdd}>
        <label className="field__label" htmlFor="store-url">Ajouter une boutique concurrente</label>
        <div className="store-form__row">
          <input
            id="store-url"
            className="field__input"
            type="text"
            placeholder="https://boutique-concurrente.com"
            value={input}
            onChange={(e) => { setInput(e.target.value); setTouched(true); }}
            disabled={adding}
          />
          <button className="btn btn--primary store-form__btn" type="submit" disabled={adding || !input.trim()}>
            {adding ? "Vérification…" : "Ajouter"}
          </button>
        </div>
      </form>

      {error && <div className="error-box" style={{ marginTop: 10 }}>⚠️ {error}</div>}
      {success && <div className="success-box">✓ {success}</div>}

      <div className="alerts__header" style={{ marginTop: 16 }}>
        <span className="alerts__title">Mes boutiques</span>
        {!loading && stores.length > 0 && <span className="alerts__count">{stores.length}</span>}
      </div>

      {loading && <div className="alerts__empty">Chargement…</div>}
      {!loading && stores.length === 0 && (
        <div className="alerts__empty">Aucune boutique pour l'instant.</div>
      )}

      {stores.length > 0 && (
        <ul className="alerts__list">
          {stores.map((s) => (
            <li key={s.id} className="alert-row">
              <div className="alert-row__info">
                <a className="alert-row__product store-link" href={s.url} target="_blank" rel="noreferrer" title={s.url}>
                  {s.domain}
                </a>
                <div className="alert-row__meta">
                  <span className={`badge ${s.platform === "SHOPIFY" ? "badge--green" : "badge--gray"}`}>
                    {s.platform === "SHOPIFY" ? "Shopify" : "Générique"}
                  </span>
                  {formatDate(s.addedAt) && <span> · ajoutée le {formatDate(s.addedAt)}</span>}
                </div>
              </div>
              <button
                className="icon-btn"
                onClick={() => handleRemove(s)}
                title={`Retirer ${s.domain}`}
                aria-label={`Retirer ${s.domain}`}
              >✕</button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
