import { useState } from "react";

interface Props {
  apiBase: string;
  onLogin: (token: string, email: string) => void;
}

/** Connexion, ou création d'un compte suivie d'une connexion automatique. */
export default function LoginForm({ apiBase, onLogin }: Props) {
  const [mode, setMode]         = useState<"login" | "register">("login");
  const [email, setEmail]       = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm]   = useState("");
  const [error, setError]       = useState("");
  const [loading, setLoading]   = useState(false);
  const creating = mode === "register";

  function switchMode() {
    setMode(creating ? "login" : "register");
    setError("");
    setConfirm("");
  }

  async function post(path: string): Promise<Response> {
    return fetch(`${apiBase}${path}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: email.trim(), password }),
    });
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError("");
    if (creating) {
      if (password.length < 8) { setError("Le mot de passe doit contenir au moins 8 caractères."); return; }
      if (password !== confirm) { setError("Les deux mots de passe ne sont pas identiques."); return; }
    }
    setLoading(true);
    try {
      if (creating) {
        const reg = await post("/auth/register");
        if (!reg.ok) {
          setError(reg.status === 409
            ? "Cette adresse est déjà utilisée. Connectez-vous, ou choisissez une autre adresse."
            : "Adresse email invalide, ou mot de passe trop court (8 caractères minimum).");
          return;
        }
      }
      const res = await post("/auth/login");
      if (!res.ok) {
        setError("Email ou mot de passe incorrect.");
        return;
      }
      const data = await res.json();
      const address = email.trim();
      // Persister le token dans chrome.storage.local
      if (typeof chrome !== "undefined" && chrome.storage) {
        chrome.storage.local.set({ spylens_token: data.token, spylens_email: address });
      }
      onLogin(data.token, address);
    } catch {
      setError("Impossible de joindre le serveur. Vérifiez que SpyLens est démarré.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="login-form">
      <div className="login-form__title">{creating ? "Créer un compte" : "Connexion"}</div>
      <p className="login-form__sub">
        {creating
          ? "Un seul compte pour l'extension et le tableau de bord."
          : "Connectez-vous pour suivre des produits et recevoir des alertes."}
      </p>
      <form onSubmit={handleSubmit}>
        <div className="field">
          <label className="field__label">Email</label>
          <input
            className="field__input"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="alice@example.com"
            required
            autoComplete="email"
          />
        </div>
        <div className="field">
          <label className="field__label">Mot de passe{creating && " (8 caractères minimum)"}</label>
          <input
            className="field__input"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="••••••••"
            required
            minLength={creating ? 8 : undefined}
            autoComplete={creating ? "new-password" : "current-password"}
          />
        </div>
        {creating && (
          <div className="field">
            <label className="field__label">Confirmer le mot de passe</label>
            <input
              className="field__input"
              type="password"
              value={confirm}
              onChange={(e) => setConfirm(e.target.value)}
              placeholder="••••••••"
              required
              autoComplete="new-password"
            />
          </div>
        )}
        {error && <div className="error-box" style={{ marginBottom: 10 }}>⚠️ {error}</div>}
        <button className="btn btn--primary" style={{ width: "100%" }} disabled={loading}>
          {loading ? (creating ? "Création…" : "Connexion…") : creating ? "Créer mon compte" : "Se connecter"}
        </button>
      </form>
      <p style={{ marginTop: 12, fontSize: 12, color: "#64748b", textAlign: "center" }}>
        {creating ? "Déjà un compte ? " : "Pas encore de compte ? "}
        <button
          type="button"
          onClick={switchMode}
          style={{ font: "inherit", background: "none", border: 0, padding: 0, color: "#3b82f6", fontWeight: 600, cursor: "pointer", textDecoration: "underline" }}
        >
          {creating ? "Se connecter" : "Créer un compte"}
        </button>
      </p>
    </div>
  );
}
