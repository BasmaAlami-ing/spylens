import { createContext, useContext } from "react";

// Thème clair / sombre : attribut data-theme sur <html>, mémorisé dans le navigateur.
// index.html applique le thème avant le premier affichage (pas de flash).

export type Theme = "light" | "dark";
const KEY = "spylens_theme";

export function initialTheme(): Theme {
  const current = document.documentElement.dataset.theme;
  if (current === "light" || current === "dark") return current;
  return window.matchMedia?.("(prefers-color-scheme: dark)").matches ? "dark" : "light";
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
  light: { grid: "#eef0f3", axis: "#6b7280", line: "#2563eb", bar: "#2563eb", barSoft: "#bfdbfe", drop: "#16a34a",
           tooltipBg: "#ffffff", tooltipBorder: "#e5e7eb", tooltipText: "#111827", dotStroke: "#ffffff",
           forecast: "#7c3aed", forecastBand: "rgba(139, 92, 246, 0.14)", today: "#9ca3af" },
  dark:  { grid: "#1f2937", axis: "#9ca3af", line: "#60a5fa", bar: "#3b82f6", barSoft: "#1e3a8a", drop: "#4ade80",
           tooltipBg: "#111827", tooltipBorder: "#374151", tooltipText: "#e5e7eb", dotStroke: "#111827",
           forecast: "#a78bfa", forecastBand: "rgba(167, 139, 250, 0.16)", today: "#6b7280" },
};

export const ThemeContext = createContext<Theme>("light");
export const useChartColors = () => CHART_COLORS[useContext(ThemeContext)];
