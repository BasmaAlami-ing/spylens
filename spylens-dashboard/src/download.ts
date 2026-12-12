// US30 — téléchargement d'un fichier protégé par le token JWT (un simple lien <a> n'enverrait pas le token)

import { API_URL, UnauthorizedError } from "./api";

/** Nom du fichier dans « attachment; filename="spylens-prix-2026-12-12.csv" » (ou la forme encodée filename*=). */
export function filenameFromDisposition(header: string | null, fallback: string): string {
  if (!header) return fallback;
  const encoded = /filename\*\s*=\s*(?:UTF-8'')?([^;]+)/i.exec(header);
  if (encoded) {
    try { return decodeURIComponent(encoded[1].trim().replace(/^"|"$/g, "")); } catch { /* forme invalide */ }
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(header);
  return plain ? plain[1].trim() : fallback;
}

/** Ajoute les filtres non vides à une adresse. */
export function withQuery(path: string, params: Record<string, string | number | null | undefined>): string {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v !== null && v !== undefined && v !== "") q.set(k, String(v));
  const s = q.toString();
  return s ? `${path}?${s}` : path;
}

export async function downloadFile(path: string, token: string, fallbackName: string): Promise<{ filename: string; rows: number | null }> {
  let res: Response;
  try {
    res = await fetch(`${API_URL}${path}`, { headers: { Authorization: `Bearer ${token}` } });
  } catch {
    throw new Error(`Impossible de joindre l'API (${API_URL}).`);
  }
  if (res.status === 401) throw new UnauthorizedError();
  if (!res.ok) {
    const body = await res.json().catch(() => ({}));
    throw new Error(body?.message ?? `Erreur ${res.status}`);
  }
  const filename = filenameFromDisposition(res.headers.get("Content-Disposition"), fallbackName);
  const rows = res.headers.get("X-Row-Count");
  const url = URL.createObjectURL(await res.blob());
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return { filename, rows: rows == null ? null : Number(rows) };
}
