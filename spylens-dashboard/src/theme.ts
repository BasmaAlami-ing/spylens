import { createContext, useContext } from "react";

// Thème sombre (par défaut) ou clair : attribut data-theme sur <html>, mémorisé dans le navigateur.
// index.html applique le thème avant le premier affichage (pas de flash).

export type Theme = "light" | "dark";
const KEY = "spylens_theme";

export function initialTheme(): Theme {
  const current = document.documentElement.dataset.theme;
  if (current === "light" || current === "dark") return current;
  return "dark";
}

export function applyTheme(theme: Theme): void {
  document.documentElement.dataset.theme = theme;
  try {
    localStorage.setItem(KEY, theme);
  } catch {
    /* stockage indisponible : le thème ne survivra pas au rechargement */
  }
}

/** Couleurs des graphiques Recharts (attributs SVG : pas de variables CSS). */
export const CHART_COLORS = {
  light: { grid: "#e3ebeb", axis: "#52686a", line: "#0d9488", bar: "#0d9488", drop: "#10201f",
           tooltipBg: "#ffffff", tooltipBorder: "#dbe5e5", tooltipText: "#10201f", dotStroke: "#ffffff",
           forecast: "#7c3aed", today: "#637878" },
  dark:  { grid: "#223032", axis: "#9bb0ae", line: "#14b3a1", bar: "#14b3a1", drop: "#e7f0ef",
           tooltipBg: "#1c2829", tooltipBorder: "#3a4e51", tooltipText: "#e7f0ef", dotStroke: "#121a1b",
           forecast: "#9f7aea", today: "#7d9391" },
};

export const ThemeContext = createContext<Theme>("dark");
export const useChartColors = () => CHART_COLORS[useContext(ThemeContext)];
