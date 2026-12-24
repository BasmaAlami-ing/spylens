import { describe, expect, it } from "vitest";
import { currentLabelSide, DropPoint, forecastLift, MAX_DROP_LABELS, placeDropLabels, priceScale, roundedStepAfter, timeTicks } from "./priceCurve";

/** Contexte de dessin qui note les commandes reçues, comme un chemin SVG. */
function recorder() {
  const log: string[] = [];
  const f = (...n: number[]) => n.map((v) => Math.round(v * 100) / 100).join(",");
  return {
    log,
    moveTo: (x: number, y: number) => { log.push(`M${f(x, y)}`); },
    lineTo: (x: number, y: number) => { log.push(`L${f(x, y)}`); },
    quadraticCurveTo: (a: number, b: number, x: number, y: number) => { log.push(`Q${f(a, b)} ${f(x, y)}`); },
    closePath: () => { log.push("Z"); },
  };
}

describe("Courbe de prix — paliers arrondis", () => {
  it("garde le prix jusqu'au relevé suivant et arrondit les deux angles", () => {
    const ctx = recorder();
    const c = roundedStepAfter(5)(ctx);
    c.lineStart(); c.point(0, 10); c.point(100, 50); c.point(200, 50); c.lineEnd();
    expect(ctx.log.slice(0, 5)).toEqual(["M0,10", "L95,10", "Q100,10 100,15", "L100,45", "Q100,50 105,50"]);
    expect(ctx.log[ctx.log.length - 1]).toBe("L200,50");
  });

  it("réduit l'arrondi quand deux changements sont très proches", () => {
    const ctx = recorder();
    const c = roundedStepAfter(10)(ctx);
    c.lineStart(); c.point(0, 0); c.point(100, 4); c.point(200, 4); c.lineEnd();
    expect(ctx.log).toContain("Q100,0 100,2");   // 4 px de haut : 2 px par angle au plus
  });

  it("ferme l'aire en revenant par la base", () => {
    const ctx = recorder();
    const c = roundedStepAfter(5)(ctx);
    c.areaStart();
    c.lineStart(); c.point(0, 10); c.point(100, 50); c.lineEnd();
    c.lineStart(); c.point(100, 90); c.point(0, 90); c.lineEnd();
    c.areaEnd();
    expect(ctx.log.filter((l) => l.startsWith("M"))).toHaveLength(1);
    expect(ctx.log).toContain("L100,90");
    expect(ctx.log.slice(-2)).toEqual(["L0,90", "Z"]);
  });
});

describe("Courbe de prix — axes", () => {
  it("choisit des prix ronds qui encadrent la courbe", () => {
    const { domain, ticks } = priceScale([339.99, 299.99, 319.99]);
    expect(domain[0]).toBeLessThan(299.99);
    expect(domain[1]).toBeGreaterThan(339.99);
    expect(ticks.length).toBeGreaterThanOrEqual(4);
    expect(ticks.length).toBeLessThanOrEqual(6);
    ticks.forEach((t) => expect(t % 10).toBe(0));
  });

  it("accepte un prix constant et ne descend pas sous zéro", () => {
    const flat = priceScale([49, 49]);
    expect(flat.domain[0]).toBeLessThan(49);
    expect(flat.domain[1]).toBeGreaterThan(49);
    expect(priceScale([0.5, 12]).domain[0]).toBe(0);
  });

  it("affiche toujours aujourd'hui, sans date collée à côté", () => {
    const now = new Date("2026-12-24T20:00:00").getTime();
    const start = now - 30 * DAY;
    const end = now + 7 * DAY;
    const gap = 3 * DAY;
    const ticks = timeTicks(start, end, now, gap);
    expect(ticks).toContain(now);
    ticks.filter((t) => t !== now).forEach((t) => {
      expect(Math.abs(t - now)).toBeGreaterThan(gap);
      expect(t).toBeGreaterThanOrEqual(start);
      expect(t).toBeLessThanOrEqual(end);
    });
    expect(ticks).toEqual([...ticks].sort((a, b) => a - b));
    // petit écran : moins de dates, mais « aujourd'hui » reste
    const small = timeTicks(start, end, now, 11 * DAY, 3);
    expect(small).toContain(now);
    expect(small.length).toBeLessThan(ticks.length);
  });
});

const DAY = 24 * 3600 * 1000;
const drop = (t: number, price: number, pct: number, latest = false): DropPoint => ({ t, price, pct, latest });

describe("Courbe de prix — étiquettes", () => {
  const history = [{ t: 0, price: 340 }, { t: 10, price: 300 }, { t: 40, price: 340 }, { t: 60, price: 320 }, { t: 100, price: 320 }];

  it("place l'étiquette à droite quand la courbe reste au-dessus", () => {
    const m = placeDropLabels([drop(10, 300, -11.8), drop(60, 320, -5.9, true)], history, 0, 100, 8, 60);
    expect(m.get(10)).toBe("right");
    expect(m.get(60)).toBe("right");
  });

  it("passe à gauche si la baisse vient d'avoir lieu (la prévision commence à droite)", () => {
    const h = [{ t: 0, price: 340 }, { t: 97, price: 320 }, { t: 100, price: 320 }];
    expect(placeDropLabels([drop(97, 320, -5.9, true)], h, 0, 100, 8, 60).get(97)).toBe("left");
  });

  it("reste à droite si le prix est déjà remonté", () => {
    const h = [{ t: 0, price: 340 }, { t: 95, price: 300 }, { t: 97, price: 340 }, { t: 100, price: 340 }];
    expect(placeDropLabels([drop(95, 300, -11.8, true)], h, 0, 100, 8, 60).get(95)).toBe("right");
  });

  it("passe à gauche si le prix baisse encore juste après", () => {
    const h = [{ t: 0, price: 340 }, { t: 50, price: 320 }, { t: 54, price: 300 }, { t: 100, price: 300 }];
    const m = placeDropLabels([drop(50, 320, -5.9), drop(54, 300, -6.3, true)], h, 0, 100, 8, 60);
    expect(m.get(50)).toBe("left");
    expect(m.get(54)).toBe("right");
  });

  it("ignore les petites baisses, évite les superpositions et limite le nombre d'étiquettes", () => {
    expect(placeDropLabels([drop(10, 300, -1.2)], history, 0, 100, 8, 60).size).toBe(0);
    // une promotion tous les 5 : les étiquettes de largeur 8 ne tiennent pas toutes
    const promos = Array.from({ length: 19 }, (_, i) => (i + 1) * 5);
    const h = [{ t: 0, price: 340 }, ...promos.flatMap((t) => [{ t, price: 313 }, { t: t + 2, price: 340 }])];
    const m = placeDropLabels(promos.map((t, i) => drop(t, 313, -7.9, i === promos.length - 1)), h, 0, 100, 8, 60);
    expect(m.size).toBeLessThanOrEqual(MAX_DROP_LABELS);
    expect(m.has(95)).toBe(true);   // la dernière baisse est toujours étiquetée
    const boxes = [...m].map(([t, s]) => (s === "right" ? [t, t + 8] : [t - 8, t])).sort((a, b) => a[0] - b[0]);
    boxes.slice(1).forEach((b, i) => expect(b[0]).toBeGreaterThanOrEqual(boxes[i][1]));
  });

  it("remonte l'étiquette du prix actuel au-dessus d'une prévision en hausse", () => {
    const f = [{ t: 100, price: 320 }, { t: 105, price: 323 }, { t: 110, price: 322 }, { t: 120, price: 400 }];
    expect(forecastLift(f, 100, 320, 8)).toBe(3);
    expect(forecastLift([{ t: 105, price: 310 }], 100, 320, 8)).toBe(0);
    expect(forecastLift([], 100, 320, 8)).toBe(0);
  });

  it("met le prix actuel à droite si le prix était plus haut juste avant", () => {
    expect(currentLabelSide(history, 100, 320, 10)).toBe("left");
    expect(currentLabelSide([{ t: 0, price: 340 }, { t: 97, price: 320 }], 100, 320, 10)).toBe("right");
  });
});
