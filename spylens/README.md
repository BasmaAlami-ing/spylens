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
