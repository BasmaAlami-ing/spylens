import { showDropLabel } from "./format";

// ---------------------------------------------------------------------------
// Géométrie de la courbe de prix (style « aire douce ») : paliers aux angles arrondis,
// graduations lisibles et étiquettes placées là où elles ne coupent pas la courbe.
// Les paliers restent exacts : entre deux relevés, le prix affiché est bien le dernier prix connu.
// ---------------------------------------------------------------------------

type XY = [number, number];

/** Ce dont la courbe a besoin pour dessiner (contexte de chemin SVG fourni par Recharts / d3-shape). */
interface PathContext {
  moveTo(x: number, y: number): void;
  lineTo(x: number, y: number): void;
  quadraticCurveTo(cx: number, cy: number, x: number, y: number): void;
  closePath(): void;
}

/** Trace une ligne brisée en arrondissant chaque angle, sans dépasser la moitié d'un segment. */
function drawRounded(ctx: PathContext, v: XY[], radius: number): void {
  for (let i = 1; i < v.length; i++) {
    const [x, y] = v[i];
    if (i === v.length - 1) { ctx.lineTo(x, y); return; }
    const [px, py] = v[i - 1];
    const [nx, ny] = v[i + 1];
    const before = Math.hypot(x - px, y - py);
    const after = Math.hypot(nx - x, ny - y);
    const r = Math.min(radius, before / 2, after / 2);
    if (r <= 0) { ctx.lineTo(x, y); continue; }
    ctx.lineTo(x - ((x - px) / before) * r, y - ((y - py) / before) * r);
    ctx.quadraticCurveTo(x, y, x + ((nx - x) / after) * r, y + ((ny - y) / after) * r);
  }
}

/** Courbe en escalier (le prix tient jusqu'au relevé suivant) aux angles arrondis. */
export function roundedStepAfter(radius: number) {
  return (ctx: PathContext) => {
    let points: XY[] = [];
    let line = NaN;   // aire : 0 = bord supérieur, 1 = retour par la base ; NaN = simple ligne
    return {
      areaStart() { line = 0; },
      areaEnd() { line = NaN; },
      lineStart() { points = []; },
      point(x: number, y: number) { points.push([+x, +y]); },
      lineEnd() {
        if (points.length > 0) {
          const back = line === 1;
          const v: XY[] = [points[0]];
          for (let i = 1; i < points.length; i++) {
            const [x0, y0] = points[i - 1];
            const [x, y] = points[i];
            v.push(back ? [x0, y] : [x, y0], [x, y]);
          }
          if (back) ctx.lineTo(v[0][0], v[0][1]); else ctx.moveTo(v[0][0], v[0][1]);
          drawRounded(ctx, v, radius);
          if (back || (line !== 0 && points.length === 1)) ctx.closePath();
        }
        line = 1 - line;
      },
    };
  };
}

/** Axe des prix : bornes et graduations rondes, avec de l'air au-dessus et au-dessous de la courbe. */
export function priceScale(values: number[], intervals = 4): { domain: [number, number]; ticks: number[] } {
  if (values.length === 0) return { domain: [0, 1], ticks: [0, 1] };
  const min = Math.min(...values);
  const max = Math.max(...values);
  const span = max - min || Math.max(max * 0.04, 1);
  const low = min - span * 0.16;
  const high = max + span * 0.12;
  const raw = (high - low) / intervals;
  const power = 10 ** Math.floor(Math.log10(raw));
  const step = [1, 2, 2.5, 5, 10].map((m) => m * power).find((s) => s >= raw * 0.999) ?? 10 * power;
  const first = Math.max(min >= 0 ? 0 : -Infinity, Math.floor(low / step));
  const last = Math.ceil(high / step);
  const ticks: number[] = [];
  for (let i = first; i <= last; i++) ticks.push(Math.round(i * step * 1e4) / 1e4);
  return { domain: [ticks[0], ticks[ticks.length - 1]], ticks };
}

const DAY = 24 * 3600 * 1000;

/**
 * Axe du temps : des jours régulièrement espacés, plus « aujourd'hui » (les dates trop proches sont retirées).
 *
 * @param gap   écart minimal avec « aujourd'hui », en durée
 * @param count nombre de dates que la largeur permet d'écrire
 */
export function timeTicks(start: number, end: number, now: number, gap: number, count = 7): number[] {
  const span = end - start;
  if (!(span > 0)) return [now];
  const stepDays = Math.max(1, Math.ceil(span / DAY / Math.max(1, count)));
  const ticks: number[] = [];
  const d = new Date(start);
  d.setHours(12, 0, 0, 0);
  if (d.getTime() < start) d.setDate(d.getDate() + 1);
  for (; d.getTime() <= end; d.setDate(d.getDate() + stepDays)) {
    if (Math.abs(d.getTime() - now) > gap) ticks.push(d.getTime());
  }
  return [...ticks, now].sort((a, b) => a - b);
}

export type Side = "left" | "right";
export interface PricePoint { t: number; price: number }
export interface DropPoint { t: number; price: number; pct: number; latest: boolean }

/** Prix affichés par la courbe entre deux instants (y compris le palier déjà en cours au début). */
function pricesBetween(history: PricePoint[], from: number, to: number): number[] {
  const held = history.filter((p) => p.t <= from).pop();
  return [...(held ? [held.price] : []), ...history.filter((p) => p.t > from && p.t < to).map((p) => p.price)];
}

export const MAX_DROP_LABELS = 7;

/**
 * Étiquettes des baisses, placées sous leur point. À droite par défaut ; à gauche si le prix baisse encore
 * juste après, ou si la prévision commence là (sauf si le prix est déjà remonté). La dernière baisse passe d'abord, puis les plus fortes ;
 * une étiquette qui en recouvrirait une autre n'est pas affichée (le point vert reste).
 *
 * @param width largeur d'une étiquette, en durée (même unité que t)
 */
export function placeDropLabels(
  drops: DropPoint[], history: PricePoint[], start: number, now: number, width: number, priceSpan: number,
): Map<number, Side> {
  const placed = new Map<number, Side>();
  const current = history[history.length - 1]?.price ?? 0;
  const boxes: { from: number; to: number; price: number }[] = [];
  const order = drops
    .filter((d) => showDropLabel(d.pct, d.latest))
    .sort((a, b) => Number(b.latest) - Number(a.latest) || Math.abs(b.pct) - Math.abs(a.pct) || b.t - a.t);

  for (const d of order) {
    if (placed.size >= MAX_DROP_LABELS) break;
    const clear = (from: number, to: number) =>
      pricesBetween(history, from, to).every((p) => p >= d.price)
      && !boxes.some((b) => b.from < to && b.to > from && Math.abs(b.price - d.price) < priceSpan * 0.12);
    const right = (d.t + width <= now || current > d.price) && clear(d.t, d.t + width);
    const left = d.t - width >= start && clear(d.t - width, d.t);
    if (!right && !left && !d.latest) continue;
    const side: Side = right || !left ? "right" : "left";
    placed.set(d.t, side);
    boxes.push(side === "right"
      ? { from: d.t, to: d.t + width, price: d.price }
      : { from: d.t - width, to: d.t, price: d.price });
  }
  return placed;
}

/** De combien (en prix) remonter une étiquette placée à droite pour ne pas couvrir le début de la prévision. */
export function forecastLift(forecast: PricePoint[], now: number, current: number, width: number): number {
  const next = forecast.filter((p) => p.t > now);
  const last = next.findIndex((p) => p.t >= now + width);   // le premier jour au-delà compte aussi (segment en cours)
  const covered = last < 0 ? next : next.slice(0, last + 1);
  return Math.max(0, ...covered.map((p) => p.price - current));
}

/** Étiquette du prix actuel, au-dessus du point : à gauche, sauf si le prix était plus haut juste avant. */
export function currentLabelSide(history: PricePoint[], now: number, current: number, width: number): Side {
  return pricesBetween(history, now - width, now).some((p) => p > current) ? "right" : "left";
}
