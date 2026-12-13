// Client de l'API Spring Boot : ajoute le token JWT et traduit les erreurs.

export const API_URL: string = import.meta.env.VITE_API_URL ?? "http://localhost:8080";

const TOKEN_KEY = "spylens_dashboard_token";
const EMAIL_KEY = "spylens_dashboard_email";

export interface Session {
  token: string;
  email: string;
}

export function loadSession(): Session | null {
  try {
    const token = localStorage.getItem(TOKEN_KEY);
    const email = localStorage.getItem(EMAIL_KEY);
    return token && email ? { token, email } : null;
  } catch {
    return null;
  }
}

export function saveSession(s: Session | null): void {
  try {
    if (s) {
      localStorage.setItem(TOKEN_KEY, s.token);
      localStorage.setItem(EMAIL_KEY, s.email);
    } else {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(EMAIL_KEY);
    }
  } catch {
    /* stockage indisponible : la session ne survivra pas au rechargement */
  }
}

/** Erreur 401 : le token est absent ou expiré, il faut se reconnecter. */
export class UnauthorizedError extends Error {
  constructor() {
    super("Session expirée, reconnectez-vous.");
  }
}

export async function apiGet<T>(path: string, token: string): Promise<T> {
  let res: Response;
  try {
    res = await fetch(`${API_URL}${path}`, { headers: { Authorization: `Bearer ${token}` } });
  } catch {
    throw new Error(`Impossible de joindre l'API (${API_URL}).`);
  }
  if (res.status === 401) throw new UnauthorizedError();
  if (!res.ok) {
    const body = await res.json().catch(() => ({}));
    throw new Error(body?.message ?? `Erreur ${res.status}`);
  }
  return res.json() as Promise<T>;
}

export async function apiPost<T>(path: string, token: string, body?: unknown): Promise<T> {
  return apiSend<T>("POST", path, token, body);
}

/** POST, PATCH ou DELETE avec le token ; une réponse vide (204) donne un objet vide. */
export async function apiSend<T>(method: "POST" | "PATCH" | "DELETE", path: string, token: string, body?: unknown): Promise<T> {
  let res: Response;
  try {
    res = await fetch(`${API_URL}${path}`, {
      method,
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error(`Impossible de joindre l'API (${API_URL}).`);
  }
  if (res.status === 401) throw new UnauthorizedError();
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data?.message ?? `Erreur ${res.status}`);
  return data as T;
}

/** Message d'erreur de l'inscription, à partir de la réponse de l'API. */
export function registerError(status: number, message?: string): string {
  if (status === 409) return "Cette adresse est déjà utilisée. Connectez-vous, ou choisissez une autre adresse.";
  if (status === 400) return "Adresse email invalide, ou mot de passe trop court (8 caractères minimum).";
  return message ?? `Erreur ${status}`;
}

/** US05 — création d'un compte, puis connexion automatique. */
export async function register(email: string, password: string): Promise<Session> {
  let res: Response;
  try {
    res = await fetch(`${API_URL}/auth/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email, password }),
    });
  } catch {
    throw new Error(`Impossible de joindre l'API (${API_URL}).`);
  }
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(registerError(res.status, data?.message));
  }
  return login(email, password);
}

export async function login(email: string, password: string): Promise<Session> {
  let res: Response;
  try {
    res = await fetch(`${API_URL}/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email, password }),
    });
  } catch {
    throw new Error(`Impossible de joindre l'API (${API_URL}).`);
  }
  if (!res.ok) throw new Error("Email ou mot de passe incorrect.");
  const data: { token: string } = await res.json();
  return { token: data.token, email };
}
