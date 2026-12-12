import { describe, expect, it } from "vitest";
import { formatChange, formatPrice } from "./format";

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
});
