# SpyLens : dashboard web

Tableau de bord de la veille concurrentielle (React 18 + Vite + TypeScript).
Il utilise l'API Spring Boot et le même compte que l'extension Chrome.

## Lancer

```bash
npm install
npm run dev          # http://localhost:5173
```

L'API doit tourner sur `http://localhost:8080`. Pour une autre adresse, copier `.env.example`
en `.env.local` et changer `VITE_API_URL`. Côté backend, l'adresse du dashboard doit être autorisée
dans `spylens.cors.allowed-origins` (par défaut `http://localhost:5173,http://localhost:4173`).

```bash
npm test             # tests unitaires (Vitest)
npm run build        # vérification TypeScript + build dans dist/
npm run preview      # sert dist/ sur http://localhost:4173
```

## Pages

| Page | US | Route API |
|---|---|---|
| Vue d'ensemble : produits suivis, changements, alertes actives, boutiques | US26 | `GET /dashboard/summary?days=7` |
| Courbe de prix : 7/30/90 jours, baisses détectées marquées, choix du produit | US27 | `GET /dashboard/products/{id}/price-chart?days=30`, `GET /watchlist` |
| Tableau comparatif : boutique, prix, stock ; tri par prix ; pastilles En stock / Rupture | US28 | `GET /products/{id}/comparison` |
| Historique des alertes : liste datée, filtres produit / type, ancien → nouveau prix | US29 | `GET /alerts/history` |
| Export CSV pour Excel : relevés de prix (filtres produit / boutique / période) et historique des alertes | US30 | `GET /exports/prices.csv`, `GET /exports/alerts.csv` |
