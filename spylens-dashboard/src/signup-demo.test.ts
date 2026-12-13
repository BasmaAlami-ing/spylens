import { describe, expect, it } from "vitest";
import { registerError } from "./api";
import { describeDemoResult, isDemoStore } from "./components/DemoPricePanel";

describe("inscription : messages d'erreur", () => {
  it("explique une adresse déjà utilisée", () => {
    expect(registerError(409)).toMatch(/déjà utilisée/);
  });
  it("explique une adresse invalide ou un mot de passe trop court", () => {
    expect(registerError(400)).toMatch(/8 caractères/);
  });
  it("reprend le message de l'API sinon", () => {
    expect(registerError(500, "Erreur interne")).toBe("Erreur interne");
    expect(registerError(502)).toBe("Erreur 502");
  });
});

describe("mode démonstration", () => {
  it("ne concerne que les boutiques fictives (.example)", () => {
    expect(isDemoStore("techmarket.example")).toBe(true);
    expect(isDemoStore("TechMarket.EXAMPLE")).toBe(true);
    expect(isDemoStore("maxicoffee.com")).toBe(false);
  });

  const base = { oldPrice: 319.99, newPrice: 287.99, currency: "EUR", changed: true, events: ["PRICE_DROP"], alertsSent: 1 };

  it("résume la baisse détectée et l'email envoyé", () => {
    expect(describeDemoResult(base)).toBe("Détecté : Baisse de prix. 1 alerte déclenchée : email envoyé.");
  });
  it("ne prétend pas avoir envoyé d'email si l'envoi n'est pas configuré", () => {
    expect(describeDemoResult({ ...base, emailsEnabled: false })).toMatch(/non configuré/);
  });
  it("accorde au pluriel et signale l'absence d'alerte", () => {
    expect(describeDemoResult({ ...base, events: ["PRICE_DROP", "PRICE_ANOMALY"], alertsSent: 2 }))
      .toMatch(/2 alertes déclenchées : emails envoyés/);
    expect(describeDemoResult({ ...base, alertsSent: 0 })).toMatch(/pas d'email/);
  });
  it("dit quand rien n'a changé", () => {
    expect(describeDemoResult({ ...base, changed: false, events: [], alertsSent: 0 })).toMatch(/aucun changement/);
  });
});
