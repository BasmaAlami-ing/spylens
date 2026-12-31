import { useEffect, useState } from "react";
import { Bell, Mail, Send } from "lucide-react";
import { apiGet, apiPost, UnauthorizedError } from "../api";
import { EVENT_LABELS, EVENT_TONE, formatChange, formatFullDate, formatPrice, plural } from "../format";
import { navigate, routeHref } from "../route";
import ExportButton from "../components/ExportButton";
import { withQuery } from "../download";

// ---------------------------------------------------------------------------
// US29 — Historique des alertes : liste datée, récentes en premier,
// filtres par produit et par type, ancien → nouveau prix
// ---------------------------------------------------------------------------

interface HistoryItem {
  id: number;
  triggeredAt: string;
  productId: number;
  productTitle: string;
  storeDomain: string;
  type: string;
  channel: "EMAIL" | "TELEGRAM";
  delivered: boolean;
  oldPrice: number | null;
  newPrice: number | null;
  changePct: number | null;
  currency: string | null;
  alertId: number | null;
}

interface History {
  items: HistoryItem[];
  total: number;
  page: number;
  size: number;
  products: { id: number; title: string; storeDomain: string }[];
  types: string[];
}

const PAGE_SIZE = 50;

interface Props {
  token: string;
  params: URLSearchParams;
  onUnauthorized: () => void;
}

export default function AlertHistoryPage({ token, params, onUnauthorized }: Props) {
  const productId = params.get("product") ?? "";
  const type = params.get("type") ?? "";
  const [data, setData] = useState<History | null>(null);
  const [items, setItems] = useState<HistoryItem[]>([]);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const filter = (next: { product?: string; type?: string }) =>
    navigate("alerts", { product: next.product ?? productId, type: next.type ?? type });

  // Rechargement complet quand un filtre change
  useEffect(() => { setPage(0); }, [productId, type]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError("");
    const q = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (productId) q.set("productId", productId);
    if (type) q.set("type", type);
    apiGet<History>(`/alerts/history?${q}`, token)
      .then((h) => {
        if (cancelled) return;
        setData(h);
        setItems((prev) => (page === 0 ? h.items : [...prev, ...h.items]));
      })
      .catch((e) => {
        if (cancelled) return;
        if (e instanceof UnauthorizedError) onUnauthorized();
        setError(e instanceof Error ? e.message : "Erreur inconnue");
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [productId, type, page, token, onUnauthorized]);

  const filtered = Boolean(productId || type);

  // Email de test : vérifie l'envoi des alertes (même mise en page qu'une vraie alerte)
  const [mail, setMail] = useState<{ sending: boolean; result: { ok: boolean; text: string } | null }>(
    { sending: false, result: null });
  async function sendTestEmail() {
    setMail({ sending: true, result: null });
    try {
      const r = await apiPost<{ message: string }>("/alerts/test-email", token);
      setMail({ sending: false, result: { ok: true, text: r.message } });
    } catch (e) {
      if (e instanceof UnauthorizedError) onUnauthorized();
      setMail({ sending: false, result: { ok: false, text: e instanceof Error ? e.message : "Erreur inconnue" } });
    }
  }

  return (
    <div className="page">
      <header className="page__header">
        <div>
          <h1 className="page__title">Historique des alertes</h1>
          <p className="page__sub">Les alertes déclenchées sur vos produits suivis, des plus récentes aux plus anciennes.</p>
        </div>
        <div className="toolbar toolbar--wrap">
          <ExportButton path={withQuery("/exports/alerts.csv", { productId, type })} token={token}
                        fallbackName="spylens-alertes.csv" onUnauthorized={onUnauthorized}
                        disabled={data?.total === 0} />
          <button className="btn btn--ghost" onClick={sendTestEmail} disabled={mail.sending}>
            <Send className="icon" size={15} aria-hidden />{mail.sending ? "Envoi…" : "Envoyer un email de test"}
          </button>
        </div>
      </header>

      {mail.result && (
        <div className={`alert ${mail.result.ok ? "alert--success" : "alert--error"}`} role="status">{mail.result.text}</div>
      )}
      {error && <div className="alert alert--error">{error}</div>}

      <section className="card" aria-busy={loading}>
        <div className="card__head history__head">
          <h2 className="card__title">
            <Bell className="icon" size={17} aria-hidden />
            {data ? plural(data.total, "alerte déclenchée", "alertes déclenchées") : "Chargement…"}
            {filtered && <span className="muted"> · filtrées</span>}
          </h2>
          <div className="toolbar toolbar--wrap">
            <label className="select">
              <span className="visually-hidden">Filtrer par produit</span>
              <select value={productId} onChange={(e) => filter({ product: e.target.value })}>
                <option value="">Tous les produits</option>
                {data?.products.map((p) => (
                  <option key={p.id} value={p.id}>{p.title} · {p.storeDomain}</option>
                ))}
              </select>
            </label>
            <label className="select">
              <span className="visually-hidden">Filtrer par type</span>
              <select value={type} onChange={(e) => filter({ type: e.target.value })}>
                <option value="">Tous les types</option>
                {data?.types.map((t) => <option key={t} value={t}>{EVENT_LABELS[t] ?? t}</option>)}
              </select>
            </label>
            {filtered && (
              <button className="btn btn--ghost" onClick={() => navigate("alerts")}>Effacer les filtres</button>
            )}
          </div>
        </div>

        {data && data.total === 0 && (
          <p className="empty">
            {filtered
              ? "Aucune alerte ne correspond à ces filtres."
              : "Aucune alerte déclenchée pour l'instant. Configurez des alertes depuis l'onglet Alertes de l'extension : elles apparaîtront ici dès qu'un changement les déclenchera."}
          </p>
        )}

        {items.length > 0 && (
          <div className="table-wrap">
            <table className="table history">
              <thead>
                <tr>
                  <th scope="col">Date</th>
                  <th scope="col">Produit</th>
                  <th scope="col">Type</th>
                  <th scope="col" className="num">Ancien prix → nouveau prix</th>
                  <th scope="col" className="hide-sm">Canal</th>
                </tr>
              </thead>
              <tbody>
                {items.map((it) => (
                  <tr key={it.id}>
                    <td className="nowrap muted history__date">{formatFullDate(it.triggeredAt)}</td>
                    <td className="history__product">
                      <a className="link-row strong" href={routeHref("prices", { product: it.productId })}
                         title="Voir la courbe de prix">{it.productTitle}</a>
                      <div className="compare__meta">{it.storeDomain}</div>
                    </td>
                    <td className="history__type"><span className={`chip chip--${EVENT_TONE[it.type] ?? "gray"}`}>{EVENT_LABELS[it.type] ?? it.type}</span></td>
                    <td className="num nowrap history__price">
                      <span className="muted">{formatPrice(it.oldPrice, it.currency)}</span>
                      {" → "}
                      <strong>{formatPrice(it.newPrice, it.currency)}</strong>
                      {it.changePct != null && it.changePct !== 0 && (
                        <span className={`history__pct ${it.changePct < 0 ? "down" : "up"}`}>{formatChange(it.changePct)}</span>
                      )}
                    </td>
                    <td className="hide-sm nowrap">
                      {it.channel === "EMAIL" ? <><Mail className="icon" size={13} aria-hidden style={{ verticalAlign: -2, marginRight: 4 }} />Email</> : "Telegram"}
                      {!it.delivered && <span className="chip chip--gray history__off" title="Canal non disponible (US18)">non envoyée</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {data && items.length < data.total && (
          <div className="history__more">
            <button className="btn btn--ghost" onClick={() => setPage((p) => p + 1)} disabled={loading}>
              {loading ? "Chargement…" : `Charger plus (${data.total - items.length} restantes)`}
            </button>
          </div>
        )}
      </section>
    </div>
  );
}
