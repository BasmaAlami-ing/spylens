import { FormEvent, useState } from "react";
import { BellRing, LineChart, Moon, ScanSearch, Sun } from "lucide-react";
import { login, register, Session } from "../api";
import { Brand } from "../components/Sidebar";
import type { Theme } from "../theme";

interface Props {
  onLogin: (session: Session) => void;
  theme: Theme;
  onToggleTheme: () => void;
}

const POINTS = [
  { icon: ScanSearch, title: "Surveillance automatique", text: "Prix et stocks de vos concurrents relus toutes les heures." },
  { icon: BellRing, title: "Alertes par email", text: "Baisse de prix, rupture, prix anormal : vous êtes prévenu tout de suite." },
  { icon: LineChart, title: "Aide à la décision", text: "Historique, comparaison des boutiques, prévision et probabilité de baisse." },
];

export default function Login({ onLogin, theme, onToggleTheme }: Props) {
  const [mode, setMode] = useState<"login" | "register">("login");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const creating = mode === "register";

  function switchMode() {
    setMode(creating ? "login" : "register");
    setError("");
    setConfirm("");
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError("");
    if (creating) {
      if (password.length < 8) { setError("Le mot de passe doit contenir au moins 8 caractères."); return; }
      if (password !== confirm) { setError("Les deux mots de passe ne sont pas identiques."); return; }
    }
    setLoading(true);
    try {
      onLogin(creating ? await register(email.trim(), password) : await login(email.trim(), password));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Erreur inconnue");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="login">
      <aside className="login__aside">
        <Brand />
        <div className="login__pitch">
          <h2>La veille concurrentielle, en automatique.</h2>
          <p>SpyLens suit les prix et les stocks de vos concurrents et vous prévient au bon moment.</p>
          <ul className="login__points">
            {POINTS.map(({ icon: Icon, title, text }) => (
              <li key={title}><Icon className="icon" size={20} aria-hidden /><span><strong>{title}</strong>{text}</span></li>
            ))}
          </ul>
        </div>
        <p className="login__foot">© 2026 SpyLens · Projet de fin d'année</p>
        <svg className="login__curve" viewBox="0 0 600 260" preserveAspectRatio="none" aria-hidden>
          <path d="M0 60H110V96H230V70H330V130H450V168H600V260H0Z" fill="currentColor" opacity="0.08" />
          <path d="M0 60H110V96H230V70H330V130H450V168H600" fill="none" stroke="currentColor" strokeWidth="2" opacity="0.35" vectorEffect="non-scaling-stroke" />
        </svg>
      </aside>

      <section className="login__panel" style={{ position: "relative" }}>
        <button className="icon-btn icon-btn--bordered login__theme" onClick={onToggleTheme} type="button"
                aria-label={theme === "dark" ? "Passer au thème clair" : "Passer au thème sombre"}>
          {theme === "dark" ? <Sun className="icon" size={17} /> : <Moon className="icon" size={17} />}
        </button>
        <form className="login__card" onSubmit={submit}>
          <h1 className="login__title">{creating ? "Créer un compte" : "Connexion"}</h1>
          <p className="login__sub">
            {creating
              ? "Un seul compte pour le tableau de bord et l'extension Chrome."
              : "Accédez à votre tableau de bord avec le compte de l'extension Chrome."}
          </p>

          <label className="field">
            <span className="field__label">Adresse email</span>
            <input className="field__input" type="email" autoComplete="username" required placeholder="nom@entreprise.fr"
                   value={email} onChange={(e) => setEmail(e.target.value)} />
          </label>
          <label className="field">
            <span className="field__label">Mot de passe{creating && " (8 caractères minimum)"}</span>
            <input className="field__input" type="password" required minLength={creating ? 8 : undefined}
                   autoComplete={creating ? "new-password" : "current-password"}
                   value={password} onChange={(e) => setPassword(e.target.value)} />
          </label>
          {creating && (
            <label className="field">
              <span className="field__label">Confirmer le mot de passe</span>
              <input className="field__input" type="password" autoComplete="new-password" required
                     value={confirm} onChange={(e) => setConfirm(e.target.value)} />
            </label>
          )}

          {error && <div className="alert alert--error" role="alert">{error}</div>}

          <button className="btn btn--primary btn--block" type="submit" disabled={loading}>
            {loading ? (creating ? "Création…" : "Connexion…") : creating ? "Créer mon compte" : "Se connecter"}
          </button>

          <p className="login__switch">
            {creating ? "Déjà un compte ?" : "Pas encore de compte ?"}{" "}
            <button type="button" className="link-button" onClick={switchMode}>
              {creating ? "Se connecter" : "Créer un compte"}
            </button>
          </p>
        </form>
      </section>
    </main>
  );
}
