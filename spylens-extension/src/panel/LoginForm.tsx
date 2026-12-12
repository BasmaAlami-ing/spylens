import { useState } from "react";

interface Props {
  apiBase: string;
  onLogin: (token: string, email: string) => void;
}

export default function LoginForm({ apiBase, onLogin }: Props) {
  const [email, setEmail]       = useState("");
  const [password, setPassword] = useState("");
  const [error, setError]       = useState("");
  const [loading, setLoading]   = useState(false);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const res = await fetch(`${apiBase}/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password }),
      });
      if (!res.ok) {
        setError("Email ou mot de passe incorrect.");
        return;
      }
      const data = await res.json();
      // Persister le token dans chrome.storage.local
      if (typeof chrome !== "undefined" && chrome.storage) {
        chrome.storage.local.set({ spylens_token: data.token, spylens_email: email });
      }
      onLogin(data.token, email);
    } catch {
      setError("Impossible de joindre le serveur.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="login-form">
      <div className="login-form__title">Connexion</div>
      <p className="login-form__sub">
        Connectez-vous pour suivre des produits et recevoir des alertes.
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
          <label className="field__label">Mot de passe</label>
          <input
            className="field__input"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="••••••••"
            required
            autoComplete="current-password"
          />
        </div>
        {error && <div className="error-box" style={{ marginBottom: 10 }}>⚠️ {error}</div>}
        <button className="btn btn--primary" style={{ width: "100%" }} disabled={loading}>
          {loading ? "Connexion…" : "Se connecter"}
        </button>
      </form>
    </div>
  );
}
