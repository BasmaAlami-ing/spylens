import { FormEvent, useEffect, useState } from "react";
import { Clapperboard } from "lucide-react";
import { apiGet, apiPost, UnauthorizedError } from "../api";
import { EVENT_LABELS, formatPrice } from "../format";

// ---------------------------------------------------------------------------
// Mode démonstration (soutenance) : simuler un changement de prix chez une
// boutique fictive. SpyLens le traite comme un vrai relevé : changements
// détectés, historique des alertes et vrais emails.
// ---------------------------------------------------------------------------

interface DemoResult {
  oldPrice: number | null;
  newPrice: number;
  currency: string;
  changed: boolean;
  events: string[];
  alertsSent: number;
  emailsEnabled?: boolean;
}

let statusRequest: Promise<boolean> | null = null;
/** Le mode démonstration est-il activé ? (une seule requête par session) */
function demoEnabled(token: string): Promise<boolean> {
  statusRequest ??= apiGet<{ enabled: boolean }>("/demo/status", token)
    .then((s) => s.enabled)
    .catch(() => { statusRequest = null; return false; });
  return statusRequest;
}

export function isDemoStore(domain: string): boolean {
  return domain.toLowerCase().endsWith(".example");
}

/** Phrase qui résume ce que SpyLens a détecté après le changement simulé. */
export function describeDemoResult(r: DemoResult): string {
  if (!r.changed) return "Prix et stock identiques au dernier relevé : aucun changement détecté.";
  const events = r.events.filter((e) => e !== "NEW_PRODUCT").map((e) => EVENT_LABELS[e] ?? e);
  const detected = events.length ? `Détecté : ${events.join(", ")}.` : "Nouveau relevé enregistré.";
  const mails = r.alertsSent === 0
    ? "Aucune alerte active ne correspond, donc pas d'email."
    : `${r.alertsSent} alerte${r.alertsSent > 1 ? "s" : ""} déclenchée${r.alertsSent > 1 ? "s" : ""} : `
      + (r.emailsEnabled === false
        ? "enregistrée dans l'historique (envoi d'emails non configuré : MAIL_PASSWORD)."
        : `email${r.alertsSent > 1 ? "s" : ""} envoyé${r.alertsSent > 1 ? "s" : ""}.`);
  return `${detected} ${mails}`;
}

interface Props {
  token: string;
  productId: number;
  storeDomain: string;
  currentPrice: number | null;
  currency: string;
  onChanged: () => void;
  onUnauthorized: () => void;
}

export default function DemoPricePanel({ token, productId, storeDomain, currentPrice, currency, onChanged, onUnauthorized }: Props) {
  const [enabled, setEnabled] = useState(false);
  const [price, setPrice] = useState("");
  const [stock, setStock] = useState<"same" | "in" | "out">("same");
  const [sending, setSending] = useState(false);
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => { demoEnabled(token).then(setEnabled); }, [token]);
  // Proposition : 10 % de moins que le prix actuel (de quoi déclencher une alerte de baisse)
  useEffect(() => {
    setPrice(currentPrice ? (Math.round(currentPrice * 90) / 100).toFixed(2) : "");
  }, [productId, currentPrice]);
  // Le résultat reste affiché après le rechargement de la courbe ; il disparaît en changeant de produit
  useEffect(() => { setResult(null); }, [productId]);

  if (!enabled || !isDemoStore(storeDomain)) return null;

  async function submit(e: FormEvent) {
    e.preventDefault();
    const value = Number(price.replace(",", "."));
    if (!Number.isFinite(value) || value <= 0) { setResult({ ok: false, text: "Indiquez un prix positif." }); return; }
    setSending(true);
    setResult(null);
    try {
      const body = { price: value, inStock: stock === "same" ? null : stock === "in" };
      const r = await apiPost<DemoResult>(`/demo/products/${productId}/price`, token, body);
      const change = r.oldPrice !== null ? `${formatPrice(r.oldPrice, r.currency)} → ${formatPrice(r.newPrice, r.currency)}. ` : "";
      setResult({ ok: true, text: change + describeDemoResult(r) });
      onChanged();
    } catch (err) {
      if (err instanceof UnauthorizedError) onUnauthorized();
      setResult({ ok: false, text: err instanceof Error ? err.message : "Erreur inconnue" });
    } finally {
      setSending(false);
    }
  }

  return (
    <section className="card demo-panel">
      <h2 className="card__title"><Clapperboard className="icon" size={17} aria-hidden /> Mode démonstration : le concurrent change son prix</h2>
      <p className="muted demo-panel__intro">
        Boutique fictive {storeDomain}. Le nouveau prix est traité comme un vrai relevé : changements détectés,
        historique des alertes et <strong>vrais emails</strong> si une alerte correspond.
      </p>
      <form className="demo-panel__form" onSubmit={submit}>
        <label className="field">
          <span className="field__label">Nouveau prix ({currency})</span>
          <input className="field__input" inputMode="decimal" value={price} onChange={(e) => setPrice(e.target.value)} />
        </label>
        <label className="field">
          <span className="field__label">Stock</span>
          <select className="field__input" value={stock} onChange={(e) => setStock(e.target.value as "same" | "in" | "out")}>
            <option value="same">Inchangé</option>
            <option value="in">En stock</option>
            <option value="out">Rupture de stock</option>
          </select>
        </label>
        <button className="btn btn--primary" type="submit" disabled={sending}>
          {sending ? "Envoi…" : "Appliquer le changement"}
        </button>
      </form>
      {result && <div className={`alert ${result.ok ? "alert--success" : "alert--error"}`} role="status">{result.text}</div>}
    </section>
  );
}
