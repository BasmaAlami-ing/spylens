export interface NavItem {
  id: string;
  label: string;
  icon: string;
  us: string;
  ready: boolean;
}

// Les pages des US suivantes apparaissent grisées jusqu'à leur réalisation
export const NAV: NavItem[] = [
  { id: "overview", label: "Vue d'ensemble", icon: "▦", us: "US26", ready: true },
  { id: "prices", label: "Courbe de prix", icon: "↗", us: "US27", ready: false },
  { id: "compare", label: "Comparatif", icon: "⇄", us: "US28", ready: false },
  { id: "alerts", label: "Historique des alertes", icon: "🔔", us: "US29", ready: false },
  { id: "export", label: "Export CSV", icon: "⤓", us: "US30", ready: false },
];

interface Props {
  current: string;
  email: string;
  onNavigate: (id: string) => void;
  onLogout: () => void;
}

export default function Sidebar({ current, email, onNavigate, onLogout }: Props) {
  return (
    <aside className="sidebar">
      <div className="brand">
        <span className="brand__icon" aria-hidden>🔍</span> SpyLens
      </div>
      <nav className="nav" aria-label="Navigation principale">
        {NAV.map((item) => (
          <button
            key={item.id}
            className={`nav__item${current === item.id ? " nav__item--active" : ""}`}
            disabled={!item.ready}
            aria-current={current === item.id ? "page" : undefined}
            title={item.ready ? undefined : `Bientôt disponible (${item.us})`}
            onClick={() => onNavigate(item.id)}
          >
            <span className="nav__icon" aria-hidden>{item.icon}</span>
            <span className="nav__label">{item.label}</span>
            {!item.ready && <span className="nav__soon">{item.us}</span>}
          </button>
        ))}
      </nav>
      <div className="sidebar__user">
        <span className="sidebar__email" title={email}>{email}</span>
        <button className="link" onClick={onLogout}>Déconnexion</button>
      </div>
    </aside>
  );
}
