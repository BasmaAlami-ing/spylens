import { describe, expect, it } from "vitest";
import { filenameFromDisposition, withQuery } from "./download";

describe("US30 — nom du fichier téléchargé", () => {
  it("lit le nom simple envoyé par le backend", () => {
    expect(filenameFromDisposition('attachment; filename="spylens-prix-2026-12-12.csv"', "x.csv"))
      .toBe("spylens-prix-2026-12-12.csv");
  });

  it("lit la forme encodée (accents)", () => {
    expect(filenameFromDisposition("attachment; filename*=UTF-8''export%20pr%C3%A9cis.csv", "x.csv"))
      .toBe("export précis.csv");
  });

  it("utilise le nom de secours sans en-tête", () => {
    expect(filenameFromDisposition(null, "spylens.csv")).toBe("spylens.csv");
  });
});

describe("US30 — filtres de l'export dans l'adresse", () => {
  it("n'ajoute que les filtres choisis", () => {
    expect(withQuery("/exports/prices.csv", { productId: 12, storeId: "", days: null })).toBe("/exports/prices.csv?productId=12");
    expect(withQuery("/exports/prices.csv", { storeId: 3, days: 30 })).toBe("/exports/prices.csv?storeId=3&days=30");
    expect(withQuery("/exports/alerts.csv", {})).toBe("/exports/alerts.csv");
  });
});
