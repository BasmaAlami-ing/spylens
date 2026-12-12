import { useEffect, useState } from "react";

// ---------------------------------------------------------------------------
// US19 — Liste des alertes avec un interrupteur pour activer / désactiver
// ---------------------------------------------------------------------------

export interface Alert {
  id: number;
  productId: number;
  productTitle: string;
  type: string;
  threshold: number | null;
  channel: string;
  active: boolean;
}

interface Props {
  apiBase: string;
  token: string;
  /** Appelé si le backend répond 401 (token expiré) */
  onUnauthorized?: () => void;
}

const TYPE_LABELS: Record<string, string> = {
  PRICE_DROP: "Baisse de prix",
  PRICE_RISE: "Hausse de prix",
  OUT_OF_STOCK: "Rupture de stock",
  BACK_IN_STOCK: "Retour en stock",
  NEW_PRODUCT: "Nouveau produit",
  PRICE_ANOMALY: "Prix anormal",
};

const CHANNEL_LABELS: Record<string, string> = {
  EMAIL: "Email",
  TELEGRAM: "Telegram",
};

function describe(a: Alert): string {
  const type = TYPE_LABELS[a.type] ?? a.type;
  const withThreshold =
    (a.type === "PRICE_DROP" || a.type === "PRICE_RISE") && a.threshold != null && a.threshold > 0;
  const channel = CHANNEL_LABELS[a.channel] ?? a.channel;
  return `${type}${withThreshold ? ` ≥ ${a.threshold} %` : ""} · ${channel}`;
}

export default function AlertsList({ apiBase, token, onUnauthorized }: Props) {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [pending, setPending] = useState<Set<number>>(new Set());

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError("");
    fetch(`${apiBase}/alerts`, { headers: { Authorization: `Bearer ${token}` } })
      .then(async (res) => {
        if (res.status === 401) {
          onUnauthorized?.();
          throw new Error("Session expirée, reconnectez-vous.");
        }
        if (!res.ok) throw new Error(`Erreur ${res.status}`);
        return (await res.json()) as Alert[];
      })
      .then((data) => { if (!cancelled) setAlerts(data); })
      .catch((e: unknown) => {
        if (!cancelled) setError(e instanceof Error ? e.message : "Erreur inconnue");
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [apiBase, token]);

  async function toggle(alert: Alert) {
    const next = !alert.active;
    setError("");
    // Mise à jour immédiate de l'interrupteur
    setAlerts((list) => list.map((a) => (a.id === alert.id ? { ...a, active: next } : a)));
    setPending((s) => new Set(s).add(alert.id));

    try {
      const res = await fetch(
        `${apiBase}/alerts/${alert.id}/${next ? "activate" : "deactivate"}`,
        { method: "PATCH", headers: { Authorization: `Bearer ${token}` } }
      );
      if (res.status === 401) onUnauthorized?.();
      if (!res.ok) throw new Error(`Erreur ${res.status}`);
      const saved: Alert = await res.json();
      // L'état renvoyé par la base fait foi
      setAlerts((list) => list.map((a) => (a.id === saved.id ? saved : a)));
    } catch {
      // Échec : on remet l'interrupteur dans son état précédent
      setAlerts((list) =>
        list.map((a) => (a.id === alert.id ? { ...a, active: alert.active } : a))
      );
      setError("Impossible de modifier l'alerte. Réessayez.");
    } finally {
      setPending((s) => {
        const copy = new Set(s);
        copy.delete(alert.id);
        return copy;
      });
    }
  }

  const activeCount = alerts.filter((a) => a.active).length;

  return (
    <section className="alerts">
      <div className="alerts__header">
        <span className="alerts__title">Mes alertes</span>
        {!loading && alerts.length > 0 && (
          <span className="alerts__count">{activeCount}/{alerts.length} actives</span>
        )}
      </div>

      {loading && <div className="alerts__empty">Chargement…</div>}

      {!loading && !error && alerts.length === 0 && (
        <div className="alerts__empty">Aucune alerte configurée.</div>
      )}

      {error && <div className="error-box" style={{ marginBottom: 8 }}>⚠️ {error}</div>}

      {alerts.length > 0 && (
        <ul className="alerts__list">
          {alerts.map((a) => (
            <li key={a.id} className={`alert-row${a.active ? "" : " alert-row--off"}`}>
              <div className="alert-row__info">
                <div className="alert-row__product" title={a.productTitle}>{a.productTitle}</div>
                <div className="alert-row__meta">{describe(a)}</div>
              </div>
              <label className="switch" title={a.active ? "Désactiver l'alerte" : "Activer l'alerte"}>
                <input
                  type="checkbox"
                  role="switch"
                  checked={a.active}
                  disabled={pending.has(a.id)}
                  onChange={() => toggle(a)}
                  aria-label={`${a.active ? "Désactiver" : "Activer"} l'alerte ${a.productTitle}`}
                />
                <span className="switch__slider" />
              </label>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
