import { useCallback, useEffect, useState } from "react";
import { loadSession, saveSession, Session } from "./api";
import Sidebar, { NAV } from "./components/Sidebar";
import Topbar from "./components/Topbar";
import Login from "./pages/Login";
import Overview from "./pages/Overview";
import PriceChartPage from "./pages/PriceChartPage";
import ComparePage from "./pages/ComparePage";
import AlertHistoryPage from "./pages/AlertHistoryPage";
import ExportPage from "./pages/ExportPage";
import { navigate, readRoute, Route } from "./route";
import { applyTheme, initialTheme, Theme, ThemeContext } from "./theme";

/** Page lue dans l'adresse (#prices?product=12) ; une page inconnue renvoie à la vue d'ensemble. */
function currentRoute(): Route {
  const r = readRoute();
  return NAV.some((n) => n.id === r.page && n.ready) ? r : { page: "overview", params: new URLSearchParams() };
}

export default function App() {
  const [session, setSession] = useState<Session | null>(() => loadSession());
  const [route, setRoute] = useState<Route>(currentRoute);
  const [theme, setTheme] = useState<Theme>(initialTheme);
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    const onHash = () => { setRoute(currentRoute()); setMenuOpen(false); };
    window.addEventListener("hashchange", onHash);
    return () => window.removeEventListener("hashchange", onHash);
  }, []);

  const toggleTheme = () => {
    const next = theme === "dark" ? "light" : "dark";
    applyTheme(next);
    setTheme(next);
  };

  const handleLogin = (s: Session) => {
    saveSession(s);
    setSession(s);
  };

  const handleLogout = useCallback(() => {
    saveSession(null);
    setSession(null);
  }, []);

  if (!session) {
    return (
      <ThemeContext.Provider value={theme}>
        <Login onLogin={handleLogin} theme={theme} onToggleTheme={toggleTheme} />
      </ThemeContext.Provider>
    );
  }

  const page = NAV.find((n) => n.id === route.page);
  return (
    <ThemeContext.Provider value={theme}>
      <div className={`shell${menuOpen ? " shell--menu" : ""}`}>
        <Sidebar current={route.page} email={session.email} onNavigate={(id) => navigate(id)} onLogout={handleLogout} />
        <div className="backdrop" onClick={() => setMenuOpen(false)} aria-hidden />
        <div className="main">
          <Topbar token={session.token} page={page} theme={theme} onToggleTheme={toggleTheme}
                  onOpenMenu={() => setMenuOpen(true)} onUnauthorized={handleLogout} />
          <main className="content">
            {route.page === "overview" && <Overview token={session.token} onUnauthorized={handleLogout} />}
            {route.page === "prices" && (
              <PriceChartPage token={session.token} email={session.email} params={route.params} onUnauthorized={handleLogout} />
            )}
            {route.page === "compare" && (
              <ComparePage token={session.token} params={route.params} onUnauthorized={handleLogout} />
            )}
            {route.page === "alerts" && (
              <AlertHistoryPage token={session.token} params={route.params} onUnauthorized={handleLogout} />
            )}
            {route.page === "export" && (
              <ExportPage token={session.token} params={route.params} onUnauthorized={handleLogout} />
            )}
          </main>
        </div>
      </div>
    </ThemeContext.Provider>
  );
}
