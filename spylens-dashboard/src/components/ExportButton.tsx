import { useState } from "react";
import { AlertTriangle, Check, Download } from "lucide-react";
import { UnauthorizedError } from "../api";
import { downloadFile } from "../download";

// US30 — bouton « Exporter en CSV » réutilisé sur les pages Courbe de prix et Historique des alertes

interface Props {
  path: string;                 // ex. /exports/prices.csv?productId=12&days=30
  token: string;
  fallbackName: string;
  onUnauthorized: () => void;
  label?: string;
  primary?: boolean;
  disabled?: boolean;
}

export default function ExportButton({ path, token, fallbackName, onUnauthorized, label = "Exporter en CSV", primary, disabled }: Props) {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);

  async function run() {
    setBusy(true);
    setMessage(null);
    try {
      const { filename, rows } = await downloadFile(path, token, fallbackName);
      setMessage({ ok: true, text: `${filename}${rows != null ? ` · ${rows} ligne${rows > 1 ? "s" : ""}` : ""}` });
    } catch (e) {
      if (e instanceof UnauthorizedError) onUnauthorized();
      setMessage({ ok: false, text: e instanceof Error ? e.message : "Export impossible" });
    } finally {
      setBusy(false);
    }
  }

  return (
    <span className="export-btn">
      <button className={`btn ${primary ? "btn--primary" : "btn--ghost"}`} onClick={run} disabled={busy || disabled}>
        <Download className="icon" size={15} aria-hidden />{busy ? "Export…" : label}
      </button>
      {message && (
        <span className={`export-btn__msg${message.ok ? "" : " export-btn__msg--error"}`} role="status">
          {message.ok ? <Check className="icon" size={14} aria-hidden /> : <AlertTriangle className="icon" size={14} aria-hidden />}{message.text}
        </span>
      )}
    </span>
  );
}
