import { ArrowLeftRight, Bell, Download, LayoutDashboard, LineChart, LogOut, Radar, type LucideIcon } from "lucide-react";

export interface NavItem {
  id: string;
  label: string;
  group: string;
  icon: LucideIcon;
  ready: boolean;
}

export const NAV: NavItem[] = [
  { id: "overview", label: "Vue d'ensemble", group: "Analyse", icon: LayoutDashboard, ready: true },
  { id: "prices", label: "Courbe de prix", group: "Analyse", icon: LineChart, ready: true },
  { id: "compare", label: "Comparatif", group: "Analyse", icon: ArrowLeftRight, ready: true },
  { id: "alerts", label: "Historique des alertes", group: "Alertes", icon: Bell, ready: true },
  { id: "export", label: "Export CSV", group: "Données", icon: Download, ready: true },
];

/** Initiales affichées dans l'avatar : « jbasmaalami.77@… » → « JB ». */
export function initials(email: string): string {
  const name = email.split("@")[0].replace(/[^a-zA-Z]/g, " ").trim();
  const parts = name.split(/\s+/).filter(Boolean);
  const letters = parts.length > 1 ? parts[0][0] + parts[1][0] : name.slice(0, 2);
  return (letters || "?").toUpperCase();
}

export function Brand({ center }: { center?: boolean }) {
  return (
    <div className={`brand${center ? " brand--center" : ""}`}>
      <span className="brand__mark" aria-hidden><Radar className="icon" size={19} strokeWidth={2.2} /></span>
      <span className="brand__name">SpyLens<span className="brand__tag">Veille concurrentielle</span></span>
    </div>
  );
}

interface Props {
  current: string;
  email: string;
  onNavigate: (id: string) => void;
  onLogout: () => void;
}

export default function Sidebar({ current, email, onNavigate, onLogout }: Props) {
  const groups = [...new Set(NAV.map((n) => n.group))];
  return (
    <aside className="sidebar" aria-label="Menu">
      <Brand />
      <nav className="nav" aria-label="Navigation principale">
        {groups.map((group) => (
          <div key={group}>
            <div className="nav__group">{group}</div>
            {NAV.filter((n) => n.group === group).map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                className={`nav__item${current === id ? " nav__item--active" : ""}`}
                aria-current={current === id ? "page" : undefined}
                onClick={() => onNavigate(id)}
              >
                <Icon className="icon" size={18} strokeWidth={1.9} aria-hidden />
                <span>{label}</span>
              </button>
            ))}
          </div>
        ))}
      </nav>
      <div className="account">
        <span className="avatar" aria-hidden>{initials(email)}</span>
        <span className="account__info">
          <span className="account__email" title={email}>{email}</span>
          <span className="account__role">Mon compte</span>
        </span>
        <button className="icon-btn" onClick={onLogout} title="Déconnexion" aria-label="Déconnexion">
          <LogOut className="icon" size={17} />
        </button>
      </div>
    </aside>
  );
}
