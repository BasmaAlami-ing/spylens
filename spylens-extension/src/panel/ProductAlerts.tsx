import { useEffect, useState } from "react";

// ---------------------------------------------------------------------------
// Alertes email du produit affiché : cocher une case crée l'alerte, la décocher
// la supprime. Les emails partent ensuite automatiquement, à chaque changement
// détecté par la relecture (toutes les heures).
// ---------------------------------------------------------------------------

interface Alert {
  id: number;
  productId: number;
  type: string;
  threshold: number | null;
  channel: string;
  active: boolean;
}

const TYPES: { type: string; label: string }[] = [
  { type: "PRICE_DROP", label: "Baisse de prix" },
  { type: "PRICE_RISE", label: "Hausse de prix" },
  { type: "OUT_OF_STOCK", label: "Rupture de stock" },
  { type: "BACK_IN_STOCK", label: "Retour en stock" },
  { type: "PRICE_ANOMALY", label: "Prix anormal" },
];
const THRESHOLDS = [0, 5, 10, 20];

interface Props {
  apiBase: string;
  token: string;
  productId: number;
  onUnauthorized?: () => void;
}

export default function ProductAlerts({ apiBase, token, productId, onUnauthorized }: Props) {
  const [alerts, setAlerts] = useState<Alert[] | null>(null);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const headers = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };

  async function call(path: string, init?: RequestInit): Promise<Response> {
    const res = await fetch(`${apiBase}${path}`, { ...init, headers });
    if (res.status === 401) { onUnauthorized?.(); throw new Error("Session expirée, reconnectez-vous."); }
    if (!res.ok) throw new Error(`Erreur ${res.status}`);
    return res;
  }

  async function load() {
    try {
      const all: Alert[] = await (await call("/alerts")).json();
      setAlerts(all.filter((a) => a.productId === productId));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Erreur inconnue");
    }
  }

  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { setAlerts(null); setError(""); load(); }, [productId, token]);

  const find = (type: string) => alerts?.find((a) => a.type === type) ?? null;

  async function toggle(type: string, on: boolean) {
    setBusy(type);
    setError("");
    try {
      const existing = find(type);
      if (on && !existing) {
        await call("/alerts", { method: "POST", body: JSON.stringify({ productId, type, threshold: null, channel: "EMAIL" }) });
      } else if (on && existing && !existing.active) {
        await call(`/alerts/${existing.id}/activate`, { method: "PATCH" });
      } else if (!on && existing) {
        await call(`/alerts/${existing.id}`, { method: "DELETE" });
      }
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Erreur inconnue");
    } finally {
      setBusy("");
    }
  }

  // Pas de modification d'alerte dans l'API : nouveau seuil = alerte remplacée
  async function changeThreshold(value: number) {
    const existing = find("PRICE_DROP");
    if (!existing) return;
    setBusy("PRICE_DROP");
    try {
      await call(`/alerts/${existing.id}`, { method: "DELETE" });
      await call("/alerts", {
        method: "POST",
        body: JSON.stringify({ productId, type: "PRICE_DROP", threshold: value > 0 ? value : null, channel: "EMAIL" }),
      });
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Erreur inconnue");
    } finally {
      setBusy("");
    }
  }

  const drop = find("PRICE_DROP");
  return (
    <div className="palerts">
      <div className="palerts__title">🔔 M'alerter par email</div>
      <p className="palerts__hint">Un email part automatiquement dès que SpyLens détecte le changement.</p>
      {alerts === null && !error && <p className="palerts__hint">Chargement…</p>}
      {alerts !== null && TYPES.map(({ type, label }) => {
        const a = find(type);
        const on = Boolean(a?.active);
        return (
          <div className="palerts__row" key={type}>
            <label className="switch" title={on ? "Désactiver" : "Activer"}>
              <input type="checkbox" checked={on} disabled={busy !== ""}
                     onChange={(e) => toggle(type, e.target.checked)} aria-label={label} />
              <span className="switch__slider" />
            </label>
            <span className="palerts__label">{label}</span>
            {type === "PRICE_DROP" && on && (
              <select className="palerts__select" value={a?.threshold ?? 0} disabled={busy !== ""}
                      onChange={(e) => changeThreshold(Number(e.target.value))} aria-label="Seuil de baisse">
                {THRESHOLDS.map((t) => <option key={t} value={t}>{t === 0 ? "toute baisse" : `≥ ${t} %`}</option>)}
              </select>
            )}
          </div>
        );
      })}
      {error && <div className="error-box" style={{ marginTop: 8 }}>⚠️ {error}</div>}
      {drop === null && alerts !== null && alerts.length === 0 && (
        <p className="palerts__hint">Aucune alerte : cochez au moins une case pour recevoir des emails.</p>
      )}
    </div>
  );
}
