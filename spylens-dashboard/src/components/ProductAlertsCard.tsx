import { useCallback, useEffect, useState } from "react";
import { BellRing } from "lucide-react";
import { apiGet, apiSend, UnauthorizedError } from "../api";

// ---------------------------------------------------------------------------
// Alertes email du produit affiché dans la courbe de prix : activer une alerte
// la crée, la désactiver la supprime. Les emails partent ensuite tout seuls à
// chaque changement détecté (relecture toutes les heures, ou mode démo).
// ---------------------------------------------------------------------------

export interface AlertItem {
  id: number;
  productId: number;
  type: string;
  threshold: number | null;
  channel: string;
  active: boolean;
}

export const ALERT_TYPES: { type: string; label: string; hint: string }[] = [
  { type: "PRICE_DROP", label: "Baisse de prix", hint: "le concurrent baisse son prix" },
  { type: "PRICE_RISE", label: "Hausse de prix", hint: "le concurrent augmente son prix" },
  { type: "OUT_OF_STOCK", label: "Rupture de stock", hint: "le produit n'est plus disponible" },
  { type: "BACK_IN_STOCK", label: "Retour en stock", hint: "le produit est de nouveau disponible" },
  { type: "PRICE_ANOMALY", label: "Prix anormal", hint: "erreur de prix ou promotion inhabituelle" },
];
const THRESHOLDS = [0, 5, 10, 20];

/** Alerte du produit pour un type (la plus récente si plusieurs). */
export function alertFor(alerts: AlertItem[], productId: number, type: string): AlertItem | null {
  const list = alerts.filter((a) => a.productId === productId && a.type === type);
  return list.length ? list[list.length - 1] : null;
}

interface Props {
  token: string;
  productId: number;
  email: string;
  onUnauthorized: () => void;
}

export default function ProductAlertsCard({ token, productId, email, onUnauthorized }: Props) {
  const [alerts, setAlerts] = useState<AlertItem[] | null>(null);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");

  const fail = useCallback((e: unknown) => {
    if (e instanceof UnauthorizedError) onUnauthorized();
    setError(e instanceof Error ? e.message : "Erreur inconnue");
  }, [onUnauthorized]);

  const load = useCallback(() => apiGet<AlertItem[]>("/alerts", token).then(setAlerts).catch(fail), [token, fail]);
  useEffect(() => { setAlerts(null); setError(""); load(); }, [productId, load]);

  async function run(type: string, action: () => Promise<unknown>) {
    setBusy(type);
    setError("");
    try {
      await action();
      await load();
    } catch (e) {
      fail(e);
    } finally {
      setBusy("");
    }
  }

  function toggle(type: string, on: boolean) {
    const a = alerts ? alertFor(alerts, productId, type) : null;
    run(type, async () => {
      if (on && !a) await apiSend("POST", "/alerts", token, { productId, type, threshold: null, channel: "EMAIL" });
      else if (on && a && !a.active) await apiSend("PATCH", `/alerts/${a.id}/activate`, token);
      else if (!on && a) await apiSend("DELETE", `/alerts/${a.id}`, token);
    });
  }

  // L'API n'a pas de modification d'alerte : un nouveau seuil remplace l'alerte
  function changeThreshold(value: number) {
    const a = alerts ? alertFor(alerts, productId, "PRICE_DROP") : null;
    if (!a) return;
    run("PRICE_DROP", async () => {
      await apiSend("DELETE", `/alerts/${a.id}`, token);
      await apiSend("POST", "/alerts", token, { productId, type: "PRICE_DROP", threshold: value > 0 ? value : null, channel: "EMAIL" });
    });
  }

  const activeCount = alerts ? ALERT_TYPES.filter(({ type }) => alertFor(alerts, productId, type)?.active).length : 0;

  return (
    <section className="card">
      <h2 className="card__title"><BellRing className="icon" size={17} aria-hidden /> Alertes email</h2>
      <p className="muted alerts-card__intro">
        Emails envoyés automatiquement à <strong>{email}</strong> dès que SpyLens détecte le changement.
        {alerts && activeCount === 0 && " Aucune alerte active : activez-en au moins une."}
      </p>
      {error && <div className="alert alert--error">{error}</div>}
      {alerts === null && !error && <p className="muted">Chargement…</p>}
      {alerts && (
        <ul className="alerts-card">
          {ALERT_TYPES.map(({ type, label, hint }) => {
            const a = alertFor(alerts, productId, type);
            const on = Boolean(a?.active);
            return (
              <li key={type} className="alerts-card__row">
                <label className="toggle">
                  <input type="checkbox" checked={on} disabled={busy !== ""} onChange={(e) => toggle(type, e.target.checked)} />
                  <span className="toggle__track" aria-hidden />
                  <span><strong>{label}</strong> <span className="muted">· {hint}</span></span>
                </label>
                {type === "PRICE_DROP" && on && (
                  <select className="field__input alerts-card__select" value={a?.threshold ?? 0} disabled={busy !== ""}
                          onChange={(e) => changeThreshold(Number(e.target.value))} aria-label="Seuil de baisse">
                    {THRESHOLDS.map((t) => <option key={t} value={t}>{t === 0 ? "toute baisse" : `baisse ≥ ${t} %`}</option>)}
                  </select>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
