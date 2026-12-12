# SpyLens : moteur d'extraction

Extrait nom, prix, devise, stock, image et variantes d'une page produit, avec trois niveaux de parseurs
essayés du plus fiable au moins fiable : `custom` (votre config) → `shopify` → `jsonld` → `generic`.

## Installation
```bash
pip install -r requirements.txt
```

## Utilisation
```bash
# un produit
python -m spylens.cli product https://boutique.com/products/mon-produit

# tout le catalogue d'une boutique Shopify (50 produits max)
python -m spylens.cli store https://boutique.com --limit 50

# avec des sélecteurs personnalisés pour un site
python -m spylens.cli --sites sites.yaml product https://exemple-boutique.com/produit/1
```
Sortie : JSON sur stdout, avertissements sur stderr. Code de sortie 1 si aucun produit n'est trouvé.

## Ajouter un site qui n'est ni Shopify ni JSON-LD
Copiez `sites.example.yaml` en `sites.yaml` et indiquez les sélecteurs CSS (`"css"` ou `"css@attribut"`).

## Prévision du prix (US24)
`POST /ml/forecast` prévoit le prix des 7 prochains jours avec ARIMA (`spylens/ml/forecast.py`),
avec repli sur la prévision naïve (dernier prix connu). Spring Boot l'appelle via `GET /products/{id}/forecast`.
```bash
# lancer le service (extraction + prévision)
uvicorn spylens.api:app --port 8000

# comparer ARIMA à la prévision naïve sur le jeu de test (≈ 2 min 30)
python -m spylens.ml.backtest
```
Méthode et résultats : [`docs/ml/US24-prevision-prix.md`](../docs/ml/US24-prevision-prix.md).

## Probabilité de baisse (US25)
`POST /ml/drop-probability` renvoie la probabilité d'une baisse d'au moins 2 % dans les 7 prochains jours
(XGBoost, modèle enregistré dans `models/drop_model.json`) et les 3 raisons principales.
```bash
# ré-entraîner et évaluer sur des produits jamais vus (≈ 25 s)
python -m spylens.ml.drop_model train
```
Méthode et résultats : [`docs/ml/US25-probabilite-baisse.md`](../docs/ml/US25-probabilite-baisse.md).

## Tests
```bash
python -m pytest
```

## Règles de bon usage
Pages publiques uniquement. Le fetcher respecte robots.txt, limite le débit (1 requête/s par site par défaut),
réessaie avec délai croissant et met les réponses en cache 5 minutes. Les chiffres de ventes ou de popularité
dérivés de ces données restent des estimations.

## Structure
```
spylens/
  models.py      Product / Variant (le « moule » commun)
  utils.py       parse_price : "1 299,99 €" -> (1299.99, "EUR")
  fetcher.py     téléchargement poli
  parsers/       shopify.py, jsonld.py, generic.py
  pipeline.py    Extractor : enchaîne fetch -> parseurs -> validation
  cli.py         ligne de commande
tests/           48 tests
```
