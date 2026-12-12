import { useCallback, useEffect, useState } from "react";
import { loadSession, saveSession, Session } from "./api";
import Sidebar, { NAV } from "./components/Sidebar";
import Login from "./pages/Login";
import Overview from "./pages/Overview";

/** Page courante lue dans l'adresse (#overview, #prices…) pour garder le bouton « précédent ». */
function currentPage(): string {
  const id = window.location.hash.replace("#", "");
  return NAV.some((n) => n.id === id && n.ready) ? id : "overview";
}

export default function App() {
  const [session, setSession] = useState<Session | null>(() => loadSession());
  const [page, setPage] = useState(currentPage);

  useEffect(() => {
    const onHash = () => setPage(currentPage());
    window.addEventListener("hashchange", onHash);
    return () => window.removeEventListener("hashchange", onHash);
  }, []);

  const handleLogin = (s: Session) => {
    saveSession(s);
    setSession(s);
  };

  const handleLogout = useCallback(() => {
    saveSession(null);
    setSession(null);
  }, []);

  if (!session) return <Login onLogin={handleLogin} />;

  return (
    <div className="layout">
      <Sidebar
        current={page}
        email={session.email}
        onNavigate={(id) => { window.location.hash = id; }}
        onLogout={handleLogout}
      />
      <main className="content">
        {page === "overview" && <Overview token={session.token} onUnauthorized={handleLogout} />}
      </main>
    </div>
  );
}
