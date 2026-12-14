import { useEffect, useMemo, useRef, useState } from "react";
import { ChevronRight, Menu, Moon, Search, Sun } from "lucide-react";
import { navigate } from "../route";
import type { Theme } from "../theme";
import type { NavItem } from "./Sidebar";
import { useFollowedProducts } from "./ProductSelect";

interface Props {
  token: string;
  page: NavItem | undefined;
  theme: Theme;
  onToggleTheme: () => void;
  onOpenMenu: () => void;
  onUnauthorized: () => void;
}

/** Barre du haut : fil d'Ariane, recherche d'un produit suivi, thème clair / sombre. */
export default function Topbar({ token, page, theme, onToggleTheme, onOpenMenu, onUnauthorized }: Props) {
  return (
    <header className="topbar">
      <button className="icon-btn topbar__menu" onClick={onOpenMenu} aria-label="Ouvrir le menu">
        <Menu className="icon" size={20} />
      </button>
      <nav className="crumbs" aria-label="Fil d'Ariane">
        <span>SpyLens</span>
        <ChevronRight className="icon" size={14} aria-hidden />
        {page && <><span>{page.group}</span><ChevronRight className="icon" size={14} aria-hidden /></>}
        <strong>{page?.label ?? "Vue d'ensemble"}</strong>
      </nav>
      <div className="topbar__actions">
        <ProductSearch token={token} onUnauthorized={onUnauthorized} />
        <button className="icon-btn icon-btn--bordered" onClick={onToggleTheme}
                title={theme === "dark" ? "Thème clair" : "Thème sombre"}
                aria-label={theme === "dark" ? "Passer au thème clair" : "Passer au thème sombre"}>
          {theme === "dark" ? <Sun className="icon" size={17} /> : <Moon className="icon" size={17} />}
        </button>
      </div>
    </header>
  );
}

/** Recherche rapide : ouvre la courbe de prix du produit choisi. */
function ProductSearch({ token, onUnauthorized }: { token: string; onUnauthorized: () => void }) {
  const { products } = useFollowedProducts(token, onUnauthorized);
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const box = useRef<HTMLDivElement>(null);

  const results = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (products ?? [])
      .filter((p) => !q || `${p.title} ${p.storeDomain}`.toLowerCase().includes(q))
      .slice(0, 8);
  }, [products, query]);

  useEffect(() => {
    const close = (e: MouseEvent) => { if (box.current && !box.current.contains(e.target as Node)) setOpen(false); };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, []);
  useEffect(() => setActive(0), [query]);

  function choose(productId: number) {
    navigate("prices", { product: productId });
    setQuery("");
    setOpen(false);
  }

  return (
    <div className="search" ref={box}>
      <label className="search__box">
        <Search className="icon" size={16} aria-hidden />
        <input
          type="search"
          placeholder="Rechercher un produit suivi…"
          aria-label="Rechercher un produit suivi"
          value={query}
          onFocus={() => setOpen(true)}
          onChange={(e) => { setQuery(e.target.value); setOpen(true); }}
          onKeyDown={(e) => {
            if (e.key === "ArrowDown") { e.preventDefault(); setActive((i) => Math.min(i + 1, results.length - 1)); }
            if (e.key === "ArrowUp") { e.preventDefault(); setActive((i) => Math.max(i - 1, 0)); }
            if (e.key === "Enter" && results[active]) choose(results[active].productId);
            if (e.key === "Escape") setOpen(false);
          }}
        />
      </label>
      {open && (
        <ul className="search__list" role="listbox">
          {results.length === 0 && <li className="search__empty">Aucun produit trouvé.</li>}
          {results.map((p, i) => (
            <li key={p.productId}>
              <button type="button" role="option" aria-selected={i === active}
                      className={`search__item${i === active ? " search__item--on" : ""}`}
                      onMouseEnter={() => setActive(i)} onClick={() => choose(p.productId)}>
                <span>{p.title}</span>
                <small>{p.storeDomain}</small>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
