import { EVENT_LABELS, formatChange } from "./format";

// ---------------------------------------------------------------------------
// « À voir en premier » : les changements les plus utiles au vendeur, un par produit
// ---------------------------------------------------------------------------

export interface RecentChange {
  productId: number;
  productTitle: string;
  storeDomain: string;
  image: string | null;
  type: string;
  oldValue: number | null;
  newValue: number | null;
  occurredAt: string;
}

/** Du plus urgent au moins urgent, avec la raison affichée sous le nom du produit. */
const REASONS: [type: string, reason: string][] = [
  ["PRICE_ANOMALY", "Prix à vérifier"],
  ["PRICE_DROP", "Baisse"],
  ["OUT_OF_STOCK", "Rupture"],
  ["PRICE_RISE", "Hausse"],
  ["BACK_IN_STOCK", "Retour en stock"],
];
const rank = (type: string) => REASONS.findIndex(([t]) => t === type);

export const reasonFor = (c: RecentChange) => `${REASONS[rank(c.type)]?.[1] ?? EVENT_LABELS[c.type] ?? c.type} chez ${c.storeDomain}`;

/** Variation en %, ou null si un des deux prix manque. */
export function changePct(c: Pick<RecentChange, "oldValue" | "newValue">): number | null {
  return c.oldValue && c.newValue != null ? ((c.newValue - c.oldValue) * 100) / c.oldValue : null;
}

/** Pastille d'un changement : la variation du prix si elle est connue, sinon le type. */
export function changeBadge(c: RecentChange): string {
  const pct = changePct(c);
  return pct ? formatChange(pct) : EVENT_LABELS[c.type] ?? c.type;
}

/** Un même relevé peut produire deux changements (baisse + prix anormal), à quelques instants d'écart. */
const SAME_CHECK_MS = 60_000;

/**
 * Choisit au plus {@code max} changements (liste reçue du plus récent au plus ancien). Seul le dernier relevé
 * de chaque produit compte : un prix anormal corrigé depuis n'est plus à voir. Ordre : un changement de chaque
 * type (du plus urgent au moins urgent), puis les suivants ; dans un type, la plus forte variation d'abord.
 */
export function topChanges(changes: RecentChange[], max = 4): RecentChange[] {
  const byProduct = new Map<number, RecentChange>();
  for (const c of changes) {
    if (rank(c.type) < 0) continue;
    const kept = byProduct.get(c.productId);
    const sameCheck = kept && Date.parse(kept.occurredAt) - Date.parse(c.occurredAt) < SAME_CHECK_MS;
    if (!kept || (sameCheck && rank(c.type) < rank(kept.type))) byProduct.set(c.productId, c);
  }
  const strength = (c: RecentChange) => Math.abs(changePct(c) ?? 0);
  const queues = REASONS.map(([type]) =>
    [...byProduct.values()].filter((c) => c.type === type).sort((a, b) => strength(b) - strength(a)));
  const top: RecentChange[] = [];
  while (top.length < max && queues.some((q) => q.length > 0)) {
    for (const q of queues) if (q.length > 0 && top.length < max) top.push(q.shift()!);
  }
  return top;
}
