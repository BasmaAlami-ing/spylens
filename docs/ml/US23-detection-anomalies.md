# US23 — Détection des prix anormaux

> En tant que système, je veux détecter les prix anormaux afin de signaler erreurs et promotions inhabituelles.
>
> Critères : un prix très éloigné de l'historique est signalé ; le seuil est configurable ;
> les faux positifs sont mesurés sur un jeu de test.

## 1. Où et quand

À chaque nouveau relevé du planificateur (US14), `ChangeDetector` (US15) compare le prix aux
**30 derniers relevés** du produit avec `PriceAnomalyDetector`. Si le prix est anormal :

- un événement `PRICE_ANOMALY` est enregistré (`old_value` = prix habituel, `new_value` = prix relevé) ;
- les alertes de type `PRICE_ANOMALY` partent par email (« ⚠️ Prix anormal : … ») ;
- `GET /products/{id}/anomalies` liste les relevés anormaux de l'historique ;
- l'extension marque ces relevés d'un point rouge sur la courbe de prix.

Le calcul est fait en Java dans le backend : il doit tourner à chaque relevé, les données sont dans
MySQL et la méthode n'a besoin d'aucune bibliothèque de ML.

## 2. Méthode : z-score robuste

Sur les N derniers prix (N = `window`) :

```
médiane = médiane(prix)
MAD     = médiane(|prix − médiane|)          (écart absolu médian)
z       = 0,6745 × (prix_nouveau − médiane) / MAD
```

La médiane et le MAD remplacent la moyenne et l'écart-type parce qu'ils **résistent aux valeurs
extrêmes** : une ancienne erreur à ×10 dans l'historique ne fausse pas le calcul suivant.
Le facteur 0,6745 rend le MAD comparable à un écart-type ; le seuil de 3,5 est celui recommandé par
Iglewicz et Hoaglin (1993) pour ce « modified z-score ».

Un prix est **anormal** si les trois conditions sont réunies :

| # | Condition | Pourquoi |
|---|---|---|
| 1 | \|z\| ≥ `threshold` — ou, si le prix n'a jamais varié (MAD = 0), écart ≥ `flat-relative-deviation` | prix loin de l'historique |
| 2 | \|écart à la médiane\| ≥ `min-relative-deviation` | sur un prix très stable, +3 % donne un z énorme sans être anormal |
| 3 | moins de 2 relevés récents à ±2 % de ce prix | un prix déjà vu (promotion habituelle, nouveau tarif installé) n'est plus anormal |

Il faut au moins `min-history` relevés pour juger un prix.

## 3. Réglages (`application.properties`)

| Propriété | Défaut | Rôle |
|---|---|---|
| `spylens.anomaly.threshold` | `3.5` | seuil sur \|z\| |
| `spylens.anomaly.window` | `30` | nombre de relevés précédents utilisés |
| `spylens.anomaly.min-history` | `5` | relevés minimum avant de juger |
| `spylens.anomaly.min-relative-deviation` | `0.10` | écart minimum à la médiane (10 %) |
| `spylens.anomaly.flat-relative-deviation` | `0.30` | écart minimum quand le prix n'a jamais varié (30 %) |

## 4. Jeu de test

`SyntheticPriceSeries` (tests) génère un jeu **étiqueté et reproductible** (graine 42) :
200 produits × 60 relevés quotidiens, prix de base entre 10 € et 500 €.

**Comportements normaux** (ne doivent pas être signalés) :

- profil stable (40 %), bruité ±1 % (40 %), tendance +0,3 %/jour (20 %) ;
- promotions habituelles : -10 % ou -15 % pendant 3 jours, tous les 14 jours (30 % des produits) ;
- changement de tarif durable : +20 % ou -15 % (20 % des produits).

**Anomalies injectées** (0 à 2 par produit, après le 10ᵉ jour) :

- erreur ×10 pendant 1 jour (virgule oubliée) ;
- erreur ÷10 pendant 1 jour ;
- promotion éclair -60 % pendant 1 ou 2 jours.

Chaque relevé à partir du 5ᵉ est évalué, soit **10 980 relevés** dont **173 anomalies**.

## 5. Résultats

Reproduire : `mvn test -Dtest=AnomalyEvaluationTest` (le tableau est affiché dans la console).

| Seuil z | Écart min | VP | FP | FN | VN | Précision | Rappel | Taux FP | F1 |
|---|---|---|---|---|---|---|---|---|---|
| 2,5 | 10 % | 166 | 85 | 7 | 10742 | 66,1 % | 96,0 % | 0,79 % | 0,783 |
| 3,0 | 10 % | 166 | 77 | 7 | 10750 | 68,3 % | 96,0 % | 0,71 % | 0,798 |
| **3,5** | **10 %** | **166** | **73** | **7** | **10754** | **69,5 %** | **96,0 %** | **0,67 %** | **0,806** |
| 4,0 | 10 % | 165 | 70 | 8 | 10757 | 70,2 % | 95,4 % | 0,65 % | 0,809 |
| 5,0 | 10 % | 165 | 63 | 8 | 10764 | 72,4 % | 95,4 % | 0,58 % | 0,823 |
| 3,5 | 5 % | 166 | 92 | 7 | 10735 | 64,3 % | 96,0 % | 0,85 % | 0,770 |
| 3,5 | 20 % | 166 | 12 | 7 | 10815 | 93,3 % | 96,0 % | 0,11 % | 0,946 |

VP = vrais positifs, FP = faux positifs, FN = faux négatifs, VN = vrais négatifs ;
taux FP = FP / (FP + VN).

**Réglages par défaut (3,5 / 10 %)** : taux de faux positifs **0,67 %**, rappel **96 %**.
Le test `default_settings_meet_the_targets` échoue si le taux de faux positifs dépasse 5 % ou si le
rappel descend sous 90 %.

### Analyse des erreurs (réglages par défaut)

| Faux positifs (73) | Nombre | Explication |
|---|---|---|
| Promotion habituelle | 41 | la **première** promotion -15 % d'un produit n'a encore jamais été vue : elle est signalée (2 jours), les suivantes non |
| Changement de tarif | 24 | les 2 premiers jours d'un nouveau tarif +20 % / -15 % sont signalés, puis le prix est « déjà vu » |
| Juste après un changement | 8 | produits « bruités », dans les 4 jours qui suivent un changement de tarif (4) ou une promotion (4) : avec ±1 % de bruit, le nouveau prix n'a pas toujours été vu 2 fois à ±2 % |

| Faux négatifs (7) | Explication |
|---|---|
| Promotion éclair | 2 promotions éclair -60 % sur le même produit : à la seconde, le prix a déjà été vu, il est considéré comme habituel |

### Choix du seuil

- Le seuil sur z change peu les résultats (de 2,5 à 5) : sur des prix, les anomalies sont
  très éloignées (×10, ÷10, -60 %), le z dépasse largement tous ces seuils.
- C'est l'**écart minimum** qui pilote les faux positifs : à 20 %, la précision passe à 93 %
  (12 faux positifs) sans perte de rappel, car les promotions -15 % ne sont plus signalées.
  Le défaut reste à 10 % pour signaler aussi les promotions inhabituelles modérées ; passer
  `spylens.anomaly.min-relative-deviation=0.20` si l'on préfère moins d'alertes.

## 6. Limites

- Jeu de test **synthétique** : il reproduit des comportements courants mais pas tous ceux d'une
  vraie boutique (soldes saisonnières, prix psychologiques). À recalculer sur des relevés réels
  quand l'historique sera suffisant.
- Les 2 premiers jours d'un changement de tarif durable sont signalés : c'est voulu (un changement
  brutal mérite d'être vu), mais compte comme faux positif ici.
- Il faut 5 relevés avant de juger : un nouveau produit n'est pas surveillé les premiers jours.
