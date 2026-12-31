import { useEffect, useState } from "react";
import { Bell, FileSpreadsheet, LineChart } from "lucide-react";
import { apiGet, UnauthorizedError } from "../api";
import ExportButton from "../components/ExportButton";
import { useFollowedProducts } from "../components/ProductSelect";
import { withQuery } from "../download";
import { navigate, routeHref } from "../route";

// ---------------------------------------------------------------------------
// US30 — Export CSV : produit, boutique, prix et date ; s'ouvre dans Excel ;
// l'export respecte le filtre choisi
// ---------------------------------------------------------------------------

interface StoreItem { id: number; domain: string }

const PERIODS: { value: string; label: string }[] = [
  { value: "7", label: "7 derniers jours" },
  { value: "30", label: "30 derniers jours" },
  { value: "90", label: "90 derniers jours" },
  { value: "all", label: "Tout l'historique" },
];

interface Props {
  token: string;
  params: URLSearchParams;
  onUnauthorized: () => void;
}

export default function ExportPage({ token, params, onUnauthorized }: Props) {
  const { products } = useFollowedProducts(token, onUnauthorized);
  const [stores, setStores] = useState<StoreItem[]>([]);
  const [count, setCount] = useState<number | null>(null);
  const [error, setError] = useState("");

  const product = params.get("product") ?? "";
  const store = params.get("store") ?? "";
  const days = params.get("days") ?? "30";                  // "7" | "30" | "90" | "all"
  const set = (next: Partial<Record<"product" | "store" | "days", string>>) =>
    navigate("export", { product, store, days, ...next });

  const filters = { productId: product, storeId: store, days: days === "all" ? "" : days };
  const pricesPath = withQuery("/exports/prices.csv", filters);

  useEffect(() => {
    apiGet<StoreItem[]>("/stores", token).then(setStores).catch(() => setStores([]));
  }, [token]);

  // Nombre de relevés que contiendra le fichier, recalculé à chaque changement de filtre
  useEffect(() => {
    let cancelled = false;
    setCount(null);
    setError("");
    apiGet<{ rows: number }>(withQuery("/exports/prices/count", filters), token)
      .then((r) => { if (!cancelled) setCount(r.rows); })
      .catch((e) => {
        if (cancelled) return;
        if (e instanceof UnauthorizedError) onUnauthorized();
        setError(e instanceof Error ? e.message : "Erreur inconnue");
      });
    return () => { cancelled = true; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [product, store, days, token, onUnauthorized]);

  return (
    <div className="page">
      <header className="page__header">
        <div>
          <h1 className="page__title">Export CSV</h1>
          <p className="page__sub">Téléchargez vos données pour les analyser dans Excel.</p>
        </div>
      </header>

      {error && <div className="alert alert--error">{error}</div>}

      <div className="export__grid">
        <section className="card export">
          <h2 className="card__title"><LineChart className="icon" size={17} aria-hidden /> Relevés de prix</h2>
          <p className="muted export__desc">Une ligne par relevé : date, produit, boutique, prix, devise, stock et lien.</p>

          <div className="export__filters">
            <label className="field">
              <span className="field__label">Produit</span>
              <span className="select">
                <select value={product} onChange={(e) => set({ product: e.target.value })}>
                  <option value="">Tous les produits suivis</option>
                  {products?.map((p) => <option key={p.productId} value={p.productId}>{p.title} · {p.storeDomain}</option>)}
                </select>
              </span>
            </label>
            <label className="field">
              <span className="field__label">Boutique</span>
              <span className="select">
                <select value={store} onChange={(e) => set({ store: e.target.value })}>
                  <option value="">Toutes les boutiques</option>
                  {stores.map((s) => <option key={s.id} value={s.id}>{s.domain}</option>)}
                </select>
              </span>
            </label>
            <label className="field">
              <span className="field__label">Période</span>
              <span className="select">
                <select value={days} onChange={(e) => set({ days: e.target.value })}>
                  {PERIODS.map((p) => <option key={p.value} value={p.value}>{p.label}</option>)}
                </select>
              </span>
            </label>
          </div>

          <div className="export__actions">
            <ExportButton
              path={pricesPath} token={token} fallbackName="spylens-prix.csv" onUnauthorized={onUnauthorized}
              label={`Télécharger le CSV${count != null ? ` (${count} relevé${count > 1 ? "s" : ""})` : ""}`}
              primary disabled={count === 0}
            />
            {count === 0 && <span className="muted">Aucun relevé avec ces filtres.</span>}
          </div>
        </section>

        <section className="card export">
          <h2 className="card__title"><Bell className="icon" size={17} aria-hidden /> Historique des alertes</h2>
          <p className="muted export__desc">
            Date, produit, boutique, type, ancien et nouveau prix, variation, canal. Pour n'exporter qu'une partie,
            utilisez les filtres de la page <a className="link-action" href={routeHref("alerts")}>Historique des alertes</a> puis
            son bouton « Exporter en CSV ».
          </p>
          <div className="export__actions">
            <ExportButton path="/exports/alerts.csv" token={token} fallbackName="spylens-alertes.csv"
                          onUnauthorized={onUnauthorized} label="Exporter tout l'historique" />
          </div>
        </section>
      </div>

      <section className="card export export--help">
        <h2 className="card__title"><FileSpreadsheet className="icon" size={17} aria-hidden /> Ouvrir dans Excel</h2>
        <p className="muted">
          Double-cliquez sur le fichier : il est prévu pour Excel en français (séparateur « ; », virgule décimale,
          accents en UTF-8). Les prix sont reconnus comme des nombres : vous pouvez trier, filtrer et faire des
          graphiques directement.
        </p>
      </section>
    </div>
  );
}
