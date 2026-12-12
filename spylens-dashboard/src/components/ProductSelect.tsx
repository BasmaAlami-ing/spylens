import { useEffect, useState } from "react";
import { apiGet, UnauthorizedError } from "../api";

// Sélecteur de produit suivi, partagé par « Courbe de prix » (US27) et « Comparatif » (US28)

export interface WatchItem {
  productId: number;
  title: string;
  storeDomain: string;
}

/** Produits suivis par l'utilisateur (GET /watchlist). null tant que la liste n'est pas chargée. */
export function useFollowedProducts(token: string, onUnauthorized: () => void) {
  const [products, setProducts] = useState<WatchItem[] | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    apiGet<WatchItem[]>("/watchlist", token)
      .then(setProducts)
      .catch((e) => {
        if (e instanceof UnauthorizedError) onUnauthorized();
        setError(e instanceof Error ? e.message : "Erreur inconnue");
        setProducts([]);
      });
  }, [token, onUnauthorized]);

  return { products, error };
}

interface Props {
  options: WatchItem[];
  value: number | null;
  onChange: (productId: number) => void;
}

export default function ProductSelect({ options, value, onChange }: Props) {
  return (
    <label className="select">
      <span className="visually-hidden">Produit</span>
      <select value={value ?? ""} onChange={(e) => onChange(Number(e.target.value))} disabled={!options.length}>
        {options.map((p) => (
          <option key={p.productId} value={p.productId}>{p.title} · {p.storeDomain}</option>
        ))}
      </select>
    </label>
  );
}

export function EmptyFollowed() {
  return (
    <section className="card"><p className="empty">
      Aucun produit suivi. Ouvrez la page d'un produit avec l'extension SpyLens et cliquez sur <strong>Suivre</strong>.
    </p></section>
  );
}
