import { useState, useEffect } from "react";
import LoginForm from "./LoginForm";
import PriceChart, { Forecast } from "./PriceChart";
import DropProbability, { DropProbabilityData } from "./DropProbability";
import AlertsList from "./AlertsList";
import StoresPanel from "./StoresPanel";
import PriceComparison from "./PriceComparison";
import ProductAlerts from "./ProductAlerts";

// ---------------------------------------------------------------------------
// Types
// ---------------------------------------------------------------------------
interface ProductData {
  url: string;
  title: string;
  price: number | null;
  currency: string | null;
  in_stock: boolean | null;
  image: string | null;
  vendor: string | null;
  source: string;
  variants: { title: string; price: number | null; in_stock: boolean | null }[];
}

type PanelState = "idle" | "loading" | "result" | "error";
type Tab = "product" | "stores" | "alerts";

const TABS: { id: Tab; label: string }[] = [
  { id: "product", label: "Produit" },
  { id: "stores", label: "Boutiques" },
  { id: "alerts", label: "Alertes" },
];

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------
function formatPrice(price: number | null, currency: string | null): string {
  if (price == null) return "—";
  const symbol = currency === "EUR" ? "€" : currency === "USD" ? "$" : currency ?? "";
  return `${price.toFixed(2)} ${symbol}`.trim();
}

function getCurrentTabUrl(): Promise<string> {
  return new Promise((resolve) => {
    if (typeof chrome === "undefined" || !chrome.tabs) {
      resolve(window.location.href);
      return;
    }
    chrome.tabs.query({ active: true, currentWindow: true }, (tabs) => {
      resolve(tabs[0]?.url ?? "");
    });
  });
}

function extractFromPage(): Promise<ProductData | null> {
  return new Promise((resolve) => {
    if (typeof chrome === "undefined" || !chrome.tabs) { resolve(null); return; }
    chrome.tabs.query({ active: true, currentWindow: true }, (tabs) => {
      const tabId = tabs[0]?.id;
      if (!tabId) { resolve(null); return; }

      // Essaie d'envoyer le message au content script
      const tryExtract = () => {
        chrome.tabs.sendMessage(tabId, { type: "EXTRACT_PRODUCT" }, (response) => {
          if (chrome.runtime.lastError || !response?.product) {
            resolve(null);
            return;
          }
          resolve(response.product as ProductData);
        });
      };

      // Injecte le content script si pas encore présent, puis extrait
      chrome.scripting.executeScript(
        { target: { tabId }, files: ["content.js"] },
        () => {
          // Petit délai pour laisser le script s'initialiser
          setTimeout(tryExtract, 100);
        }
      );
    });
  });
}

const API_BASE = "http://localhost:8080";

// ---------------------------------------------------------------------------
// Component
// ---------------------------------------------------------------------------
export default function App() {
  const [state, setState] = useState<PanelState>("idle");
  const [currentUrl, setCurrentUrl] = useState<string>("");
  const [product, setProduct] = useState<ProductData | null>(null);
  const [error, setError] = useState<string>("");
  const [followed, setFollowed] = useState(false);
  const [followError, setFollowError] = useState("");
  const [token, setToken] = useState<string | null>(null);
  const [userEmail, setUserEmail] = useState<string | null>(null);
  const [showLogin, setShowLogin] = useState(false);
  const [priceHistory, setPriceHistory] = useState<
    { date: string; price: number; currency: string | null; inStock: boolean | null }[]
  >([]);
  const [productId, setProductId] = useState<number | null>(null);
  const [tab, setTab] = useState<Tab>("product");
  const [anomalyDates, setAnomalyDates] = useState<string[]>([]);
  const [forecast, setForecast] = useState<Forecast | null>(null);
  const [forecastError, setForecastError] = useState("");
  const [dropProba, setDropProba] = useState<DropProbabilityData | null>(null);
  const [dropError, setDropError] = useState("");

  // Charge l'URL de l'onglet actif et le token stocké
  useEffect(() => {
    getCurrentTabUrl().then(setCurrentUrl);
    // Lire le token depuis chrome.storage.local (persistant entre sessions)
    if (typeof chrome !== "undefined" && chrome.storage) {
      chrome.storage.local.get(["spylens_token", "spylens_email"], (result) => {
        if (result.spylens_token) setToken(result.spylens_token);
        if (result.spylens_email) setUserEmail(result.spylens_email);
      });
    } else {
      const stored = localStorage.getItem("spylens_token");
      setToken(stored);
    }
  }, []);

  // Met à jour l'URL quand l'onglet change
  useEffect(() => {
    if (typeof chrome === "undefined" || !chrome.tabs) return;
    const listener = (tabId: number, changeInfo: chrome.tabs.TabChangeInfo) => {
      if (changeInfo.url) {
        chrome.tabs.query({ active: true, currentWindow: true }, (tabs) => {
          if (tabs[0]?.id === tabId) setCurrentUrl(changeInfo.url!);
        });
      }
    };
    chrome.tabs.onUpdated.addListener(listener);
    return () => chrome.tabs.onUpdated.removeListener(listener);
  }, []);

  // ── Analyser ─────────────────────────────────────────────
  async function handleAnalyse() {
    setState("loading");
    setError("");
    setProduct(null);
    setFollowed(false);
    setFollowError("");
    setProductId(null);      // évite d'afficher l'historique / la comparaison du produit précédent
    setPriceHistory([]);
    setAnomalyDates([]);
    setForecast(null);
    setForecastError("");
    setDropProba(null);
    setDropError("");

    try {
      // Toujours récupérer l'URL courante au moment du clic
      const url = await getCurrentTabUrl();
      setCurrentUrl(url);

      // 1. Essayer d'abord l'extraction directe depuis le DOM (content script)
      const local = await extractFromPage();
      if (local) {
        setProduct(local);
        setState("result");
        return;
      }

      // 2. Fallback : passer par le backend Spring Boot → service Python
      const res = await fetch(
        `${API_BASE}/extract/product`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ url }),
        }
      );

      if (!res.ok) {
        const body = await res.json().catch(() => ({}));
        throw new Error(body?.message ?? `Erreur ${res.status}`);
      }

      const data: ProductData = await res.json();
      setProduct(data);
      setState("result");
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : "Erreur inconnue");
      setState("error");
    }
  }

  // ── Suivre ───────────────────────────────────────────────
  async function handleFollow() {
    if (!product || !token) return;
    setFollowError("");
    try {
      const res = await fetch(`${API_BASE}/watchlist`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          url: product.url,
          title: product.title,
          image: product.image,
          price: product.price,
          currency: product.currency,
          inStock: product.in_stock,
        }),
      });
      if (res.ok) {
        const data = await res.json();
        setFollowed(true);
        // Charger l'historique du produit
        if (data.productId) {
          setProductId(data.productId);
          fetchHistory(data.productId);
        }
      } else if (res.status === 401) {
        // Session expirée : reconnexion nécessaire
        handleLogout();
        setShowLogin(true);
      } else {
        const body = await res.json().catch(() => ({}));
        setFollowError(body?.message ?? `Le suivi a échoué (erreur ${res.status}).`);
      }
    } catch {
      setFollowError(`Impossible de joindre l'API (${API_BASE}). Vérifiez que SpyLens est démarré.`);
    }
  }

  async function fetchHistory(pid: number) {
    try {
      const res = await fetch(`${API_BASE}/products/${pid}/prices`);
      if (res.ok) {
        const data = await res.json();
        setPriceHistory(data);
      }
    } catch { /* silencieux */ }

    // US23 — relevés anormaux, marqués en rouge sur la courbe
    if (!token) return;
    try {
      const res = await fetch(`${API_BASE}/products/${pid}/anomalies`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (res.ok) {
        const report: { anomalies: { date: string }[] } = await res.json();
        setAnomalyDates(report.anomalies.map((a) => a.date));
      }
    } catch { /* silencieux */ }

    // US24 — prévision du prix sur 7 jours (ARIMA)
    try {
      const res = await fetch(`${API_BASE}/products/${pid}/forecast`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (res.ok) {
        setForecast(await res.json());
      } else if (res.status === 503) {
        setForecastError("Prévision indisponible : le service Python ne répond pas.");
      }
    } catch {
      setForecastError("Prévision indisponible.");
    }

    // US25 — probabilité de baisse dans les 7 prochains jours (XGBoost)
    try {
      const res = await fetch(`${API_BASE}/products/${pid}/drop-probability`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (res.ok) {
        setDropProba(await res.json());
      } else if (res.status === 503) {
        setDropError("Probabilité de baisse indisponible : le service Python ne répond pas.");
      }
    } catch {
      setDropError("Probabilité de baisse indisponible.");
    }
  }

  // ── Fermer ───────────────────────────────────────────────
  function handleClose() {
    window.close();
  }

  // ── Connexion réussie ─────────────────────────────────────
  function handleLogin(newToken: string, email: string) {
    setToken(newToken);
    setUserEmail(email);
    setShowLogin(false);
  }

  // ── Déconnexion ───────────────────────────────────────────
  function handleLogout() {
    setToken(null);
    setUserEmail(null);
    setFollowed(false);
    if (typeof chrome !== "undefined" && chrome.storage) {
      chrome.storage.local.remove(["spylens_token", "spylens_email"]);
    }
  }

  // ── Rendu ────────────────────────────────────────────────
  return (
    <div>
      {/* Header */}
      <header className="header">
        <div className="header__logo">
          <span>🔍</span>
          <span>SpyLens</span>
        </div>
        <div style={{ display: "flex", gap: 6, alignItems: "center" }}>
          {!token && (
            <button
              className="btn btn--primary"
              style={{ padding: "4px 10px", fontSize: 12 }}
              onClick={() => setShowLogin(!showLogin)}
            >
              {showLogin ? "Annuler" : "Connexion"}
            </button>
          )}
          <button className="header__close" onClick={handleClose} title="Fermer">✕</button>
        </div>
      </header>

      {/* Barre utilisateur connecté */}
      {token && userEmail && (
        <div className="user-bar">
          <span>✓ {userEmail}</span>
          <button className="user-bar__logout" onClick={handleLogout}>Déconnexion</button>
        </div>
      )}

      {/* Barre d'état URL */}
      {!showLogin && (
        <div className="status-bar">
          <span className={`status-bar__dot status-bar__dot--${token ? "connected" : "disconnected"}`} />
          <span className="status-bar__url" title={currentUrl}>
            {currentUrl || "Aucune page détectée"}
          </span>
        </div>
      )}

      {/* Onglets */}
      {!showLogin && (
        <nav className="tabs" role="tablist">
          {TABS.map((t) => (
            <button
              key={t.id}
              role="tab"
              aria-selected={tab === t.id}
              className={`tabs__btn${tab === t.id ? " tabs__btn--active" : ""}`}
              onClick={() => setTab(t.id)}
            >{t.label}</button>
          ))}
        </nav>
      )}

      {/* Corps */}
      <div className="body">

        {/* Formulaire de connexion */}
        {showLogin && (
          <LoginForm apiBase={API_BASE} onLogin={handleLogin} />
        )}

        {/* Onglet Produit */}
        {!showLogin && tab === "product" && (
          <>
            {state === "idle" && (
              <div className="idle">
                <div className="idle__icon">🛍️</div>
                <p className="idle__text">
                  Naviguez sur une page produit puis cliquez sur <strong>Analyser</strong>.
                </p>
              </div>
            )}

            {state === "loading" && (
              <div className="spinner">
                <div className="spinner__circle" />
                <span>Extraction en cours…</span>
              </div>
            )}

            {state === "error" && (
              <div className="error-box">⚠️ {error}</div>
            )}

            {state === "result" && product && (
              <div className="product-card">
                <div className="product-card__img">
                  {product.image
                    ? <img src={product.image} alt={product.title} />
                    : <span>Pas d'image</span>}
                </div>
                <div className="product-card__body">
                  <div className="product-card__title">{product.title}</div>
                  {product.vendor && <div className="product-card__vendor">{product.vendor}</div>}
                  <div className="product-card__price-row">
                    <span className="product-card__price">
                      {formatPrice(product.price, product.currency)}
                    </span>
                    {product.in_stock === true  && <span className="badge badge--green">En stock</span>}
                    {product.in_stock === false && <span className="badge badge--red">Rupture</span>}
                    {product.in_stock == null   && <span className="badge badge--gray">Stock inconnu</span>}
                  </div>
                  <div className="product-card__source">Source : {product.source}</div>
                  {product.variants && product.variants.length > 0 && (
                    <div style={{ marginTop: 10 }}>
                      <div style={{ fontSize: 11, color: "#64748b", marginBottom: 4, fontWeight: 600 }}>
                        VARIANTES ({product.variants.length})
                      </div>
                      <div style={{ display: "flex", flexWrap: "wrap", gap: 4 }}>
                        {product.variants.slice(0, 6).map((v, i) => (
                          <span
                            key={i}
                            className={`badge ${v.in_stock === false ? "badge--red" : "badge--gray"}`}
                            title={v.price != null ? formatPrice(v.price, product.currency) : ""}
                          >{v.title}</span>
                        ))}
                        {product.variants.length > 6 && (
                          <span className="badge badge--gray">+{product.variants.length - 6}</span>
                        )}
                      </div>
                    </div>
                  )}
                  {/* Historique des prix */}
                  {productId && (
                    <PriceChart
                      points={priceHistory}
                      currency={product.currency}
                      anomalies={anomalyDates}
                      forecast={forecast}
                      forecastError={forecastError}
                    />
                  )}
                  {productId && <DropProbability data={dropProba} error={dropError} />}
                </div>
              </div>
            )}

            <div className="btn-row">
              <button
                className="btn btn--primary"
                onClick={handleAnalyse}
                disabled={state === "loading"}
              >Analyser</button>

              <button
                className={`btn ${followed ? "btn--muted" : "btn--success"}`}
                onClick={token ? handleFollow : () => setShowLogin(true)}
                disabled={!product || followed || state === "loading"}
                title={!token ? "Connectez-vous pour suivre ce produit" : undefined}
              >
                {followed ? "✓ Suivi" : "Suivre"}
              </button>
            </div>

            {followError && <div className="error-box" style={{ marginTop: 10 }}>⚠️ {followError}</div>}

            {/* Alertes email du produit suivi (créées par défaut au clic sur « Suivre ») */}
            {followed && token && productId && (
              <ProductAlerts apiBase={API_BASE} token={token} productId={productId} onUnauthorized={handleLogout} />
            )}

            {!token && (
              <p style={{ marginTop: 10, fontSize: 12, color: "#94a3b8", textAlign: "center", cursor: "pointer" }}
                 onClick={() => setShowLogin(true)}>
                <u>Connectez-vous</u> pour utiliser la surveillance.
              </p>
            )}

            {/* US21 — Comparaison entre boutiques (après « Suivre ») */}
            {state === "result" && token && productId && (
              <PriceComparison
                apiBase={API_BASE}
                token={token}
                productId={productId}
                onUnauthorized={handleLogout}
              />
            )}
          </>
        )}

        {/* Onglets Boutiques (US20) et Alertes (US19) : réservés aux utilisateurs connectés */}
        {!showLogin && tab !== "product" && !token && (
          <div className="idle">
            <div className="idle__icon">🔒</div>
            <p className="idle__text">
              <u style={{ cursor: "pointer" }} onClick={() => setShowLogin(true)}>Connectez-vous</u>{" "}
              pour gérer vos {tab === "stores" ? "boutiques" : "alertes"}.
            </p>
          </div>
        )}

        {!showLogin && tab === "stores" && token && (
          <StoresPanel apiBase={API_BASE} token={token} currentUrl={currentUrl} onUnauthorized={handleLogout} />
        )}

        {!showLogin && tab === "alerts" && token && (
          <AlertsList apiBase={API_BASE} token={token} onUnauthorized={handleLogout} />
        )}
      </div>
    </div>
  );
}
