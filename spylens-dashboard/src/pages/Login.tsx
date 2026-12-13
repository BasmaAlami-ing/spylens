import { FormEvent, useState } from "react";
import { login, register, Session } from "../api";

interface Props {
  onLogin: (session: Session) => void;
}

export default function Login({ onLogin }: Props) {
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
      <form className="login__card" onSubmit={submit}>
        <div className="brand brand--dark">
          <span className="brand__icon" aria-hidden>🔍</span> SpyLens
        </div>
        <h1 className="login__title">{creating ? "Créer un compte" : "Tableau de bord"}</h1>
        <p className="login__sub">
          {creating
            ? "Un seul compte pour le tableau de bord et l'extension Chrome."
            : "Connectez-vous avec le même compte que l'extension Chrome."}
        </p>

        <label className="field">
          <span className="field__label">Email</span>
          <input className="field__input" type="email" autoComplete="username" required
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
    </main>
  );
}
