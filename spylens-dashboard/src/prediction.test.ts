import { describe, expect, it } from "vitest";
import { chartEnd, dayTime, Forecast, friendlyError, levelInfo, mergeForecast, methodLabel, percent, signedPct, trendInfo } from "./prediction";

const NOW = new Date("2026-12-16T10:00:00").getTime();
const DAY = 24 * 3600 * 1000;

function forecast(over: Partial<Forecast> = {}): Forecast {
  return {
    productId: 1, currency: "EUR", method: "ARIMA(2,1,2)", horizon: 3, lastPrice: 319.99, lastDate: "2026-12-16",
    naive: 319.99, historyDays: 90, reason: null, expectedChangePct: 0.8, trend: "STABLE",
    points: [
      { date: "2026-12-17", price: 320.5, lower: 310, upper: 331 },
      { date: "2026-12-18", price: 321.4, lower: 305, upper: 337 },
      { date: "2026-12-19", price: 322.53, lower: 300, upper: 345 },
    ],
    ...over,
  };
}

const history = [
  { t: NOW - 20 * DAY, price: 339.99 },
  { t: NOW - 5 * DAY, price: 319.99 },
  { t: NOW, price: 319.99 },   // point « maintenant » renvoyé par l'API
];

describe("Prédiction — courbe prolongée par la prévision ARIMA", () => {
  it("sans prévision, garde l'historique tel quel", () => {
    expect(mergeForecast(history, null, NOW, 319.99)).toEqual(history);
  });

  it("part du prix actuel à « maintenant » puis ajoute un point par jour prévu", () => {
    const rows = mergeForecast(history, forecast(), NOW, 319.99);
    expect(rows).toHaveLength(3 + 3);
    const join = rows.find((r) => r.t === NOW)!;
    expect(join.price).toBe(319.99);           // le relevé reste
    expect(join.forecast).toBe(319.99);        // la prévision part de là, sans trou
    expect(join.band).toEqual([319.99, 319.99]);
    const last = rows[rows.length - 1];
    expect(last).toEqual({ t: dayTime("2026-12-19"), forecast: 322.53, band: [300, 345] });
    expect(rows.map((r) => r.t)).toEqual([...rows.map((r) => r.t)].sort((a, b) => a - b));
  });

  it("ajoute le point de départ s'il n'existe pas dans l'historique", () => {
    const rows = mergeForecast(history.slice(0, 2), forecast(), NOW, 319.99);
    expect(rows.find((r) => r.t === NOW)).toEqual({ t: NOW, forecast: 319.99, band: [319.99, 319.99] });
  });

  it("étend l'axe du temps jusqu'au dernier jour prévu", () => {
    expect(chartEnd(NOW, null)).toBe(NOW);
    expect(chartEnd(NOW, forecast())).toBe(dayTime("2026-12-19"));
  });
});

describe("Prédiction — libellés", () => {
  it("traduit la tendance et le niveau de probabilité", () => {
    expect(trendInfo("BAISSE")).toEqual({ label: "En baisse", tone: "green" });
    expect(trendInfo("HAUSSE")).toEqual({ label: "En hausse", tone: "red" });
    expect(trendInfo("STABLE").label).toBe("Stable");
    expect(levelInfo("FORTE").label).toBe("Probabilité forte");
    expect(levelInfo("MOYENNE").tone).toBe("amber");
    expect(levelInfo("FAIBLE").tone).toBe("gray");
  });

  it("explique le repli sur la prévision naïve", () => {
    expect(methodLabel(forecast())).toBe("ARIMA(2,1,2)");
    expect(methodLabel(forecast({ method: "NAIVE" }))).toBe("prévision naïve (dernier prix connu)");
  });

  it("formate les pourcentages à la française", () => {
    expect(signedPct(0.8)).toBe("+0,8 %");
    expect(signedPct(-3.44)).toBe("−3,4 %");
    expect(signedPct(0.02)).toBe("0 %");
    expect(percent(0.246)).toBe(25);
    expect(percent(0.993)).toBe(99);
  });
});

describe("Prédiction — moteur Python arrêté", () => {
  it("remplace le détail technique par une phrase claire", () => {
    expect(friendlyError("Service de prévision indisponible : service Python injoignable (I/O error on POST)"))
      .toBe("le moteur Python ne répond pas, réessayez dans un instant");
    expect(friendlyError("Produit introuvable")).toBe("Produit introuvable");
  });
});
