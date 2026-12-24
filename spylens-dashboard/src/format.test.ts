import { describe, expect, it } from "vitest";
import { formatChange, formatPrice, formatRoundPrice, periodDelta, shortDay, showDropLabel } from "./format";

describe("US29 — variation entre ancien et nouveau prix", () => {
  it("affiche le signe et une décimale à la française", () => {
    expect(formatChange(-23.08)).toBe("−23,1 %");
    expect(formatChange(5)).toBe("+5 %");
    expect(formatChange(12.345)).toBe("+12,3 %");
  });

  it("affiche 0 % sans signe et un tiret sans valeur", () => {
    expect(formatChange(0)).toBe("0 %");
    expect(formatChange(-0.04)).toBe("0 %");
    expect(formatChange(null)).toBe("—");
  });
});

describe("prix", () => {
  it("formate en euros par défaut", () => {
    expect(formatPrice(1299.9).replace(/\s/g, " ")).toBe("1 299,90 €");
    expect(formatPrice(null)).toBe("—");
  });

  it("enlève les centimes des graduations entières", () => {
    expect(formatRoundPrice(1300).replace(/\s/g, " ")).toBe("1 300 €");
    expect(formatRoundPrice(12.5).replace(/\s/g, " ")).toBe("12,50 €");
    expect(formatRoundPrice(300, "USD").replace(/\s/g, " ")).toBe("300 $");
  });
});

describe("nouveau design : variations et dates", () => {
  it("compare deux périodes", () => {
    expect(periodDelta(14, 6)).toEqual({ text: "+133 %", dir: "up" });
    expect(periodDelta(3, 4)).toEqual({ text: "−25 %", dir: "down" });
    expect(periodDelta(5, 5)).toEqual({ text: "stable", dir: "flat" });
    expect(periodDelta(2, 0)).toEqual({ text: "nouveau", dir: "up" });
  });
  it("raccourcit les dates de l'axe", () => {
    expect(shortDay("2026-12-14")).toBe("14/12");
  });
});

describe("US27 — étiquettes des baisses sur la courbe", () => {
  it("étiquette la dernière baisse et les baisses d'au moins 3 %", () => {
    expect(showDropLabel(-1.1, true)).toBe(true);
    expect(showDropLabel(-11.8, false)).toBe(true);
    expect(showDropLabel(-3, false)).toBe(true);
    expect(showDropLabel(-1.1, false)).toBe(false);
  });
});
