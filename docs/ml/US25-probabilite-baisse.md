# US25 — Probabilité de baisse du prix (XGBoost)

> En tant qu'utilisateur, je veux une probabilité de baisse de prix (XGBoost) afin de choisir le bon
> moment pour agir.
>
> Critères : le modèle renvoie une probabilité entre 0 et 1 ; il est évalué sur des données non vues ;
> ses performances sont documentées.

## 1. La question posée au modèle

**« Le prix va-t-il baisser d'au moins 2 % dans les 7 prochains jours ? »**

Étiquette du jour *t* : 1 si le prix minimum des jours *t+1 … t+7* est ≤ prix(*t*) × 0,98, sinon 0.
Le modèle (classification binaire, `binary:logistic`) renvoie une **probabilité entre 0 et 1**.

## 2. Variables d'entrée (`spylens/ml/drop_features.py`)

Calculées pour chaque jour avec **les prix des jours passés uniquement** (fenêtres glissantes vers le
passé). Un test vérifie qu'en modifiant les prix futurs, les variables passées ne changent pas.

| Variable | Description |
|---|---|
| `ret_1`, `ret_3`, `ret_7`, `ret_14` | variation du prix sur 1, 3, 7 et 14 jours |
| `pos_max30`, `pos_min30`, `pos_med30` | écart au plus haut, au plus bas et à la médiane sur 30 jours |
| `vol_7`, `vol_30` | volatilité : écart-type des variations quotidiennes |
| `days_since_change`, `days_since_drop` | jours depuis le dernier changement / la dernière baisse |
| `drops_30` | nombre de baisses (> 0,5 %) sur 30 jours |
| `zscore_30` | z-score robuste de l'US23 (médiane / MAD sur 30 jours) |
| `dow` | jour de la semaine |

Il faut **14 jours** d'historique minimum ; les relevés irréguliers sont d'abord ramenés à un prix
par jour (même préparation que l'US24).

## 3. Données et protocole

**Jeu synthétique reproductible** (`spylens/ml/drop_dataset.py`, graine 7) : 600 produits × 120 jours.

| Profil | Part | Baisse prévisible ? |
|---|---|---|
| PROMO_HEBDO : -10 à -20 % chaque week-end | 15 % | oui (cycle) |
| PROMO_MENSUELLE : -10 à -25 % pendant 4 jours, tous les 25 à 35 jours | 15 % | en partie |
| HAUSSE_TEMPORAIRE : +10 à +20 % pendant 3 à 10 jours puis retour | 15 % | oui (après une hausse) |
| PALIERS : changements de tarif aléatoires | 20 % | non |
| TENDANCE_BAISSE / TENDANCE_HAUSSE : ±0,4 %/jour | 20 % | oui |
| MARCHE_ALEATOIRE : ±1,2 %/jour au hasard | 15 % | non |

Soit 59 400 exemples (produit × jour), dont 36 % suivis d'une baisse.

**Données non vues : découpage par produit**, pas par jour. Un même produit n'apparaît que dans un
seul des trois ensembles, sinon le modèle « reconnaîtrait » la série :

| Ensemble | Produits | Rôle |
|---|---|---|
| Entraînement | 420 (70 %) | apprendre |
| Validation | 90 (15 %) | arrêt anticipé (on garde le nombre d'arbres qui minimise l'erreur de validation) |
| **Test** | **90 (15 %)** | **mesure finale, utilisé une seule fois** — 8 910 jours |

**Modèle** : XGBoost (API native), 600 arbres maximum, profondeur 4, `eta` 0,05, sous-échantillonnage
80 % des lignes et des colonnes, arrêt anticipé après 40 itérations sans progrès → **317 arbres retenus**.

**Références** pour juger le modèle :
- *probabilité constante* = taux de baisse de l'entraînement (35,3 %) pour tous les jours ;
- *régression logistique* (statsmodels) sur les mêmes variables standardisées.

Reproduire : `python -m spylens.ml.drop_model train` (≈ 25 s). Le modèle est enregistré dans
`spylens/models/drop_model.json`, ses métadonnées et métriques dans `drop_model.meta.json`.

## 4. Résultats sur les 90 produits de test

| Modèle | AUC ROC | AUC PR | Brier ↓ | Log loss ↓ | Exactitude | Précision | Rappel |
|---|---|---|---|---|---|---|---|
| **XGBoost** | **0,957** | **0,946** | **0,078** | **0,244** | **88,5 %** | **92,4 %** | 77,5 % |
| Régression logistique | 0,897 | 0,832 | 0,117 | 0,396 | 85,1 % | 82,8 % | 78,9 % |
| Probabilité constante | 0,500 | 0,397 | 0,241 | 0,676 | 60,3 % | — | 0 % |

Précision, rappel et exactitude au seuil de 50 %.

- **AUC ROC** : probabilité qu'un jour suivi d'une baisse reçoive un score plus élevé qu'un jour sans
  baisse (0,5 = hasard, 1 = parfait).
- **Brier** : erreur quadratique moyenne de la probabilité (0 = parfait ; 0,241 pour la constante).
- XGBoost fait nettement mieux que la régression logistique : il capte des effets non linéaires
  (« beaucoup de baisses récentes **et** prix au-dessus de son plus bas » → promotion qui revient).

### Calibration : quand le modèle annonce X %, la baisse arrive-t-elle X fois sur 100 ?

| Probabilité annoncée | Jours | Moyenne annoncée | Baisse observée |
|---|---|---|---|
| 0–10 % | 3 414 | 2,0 % | 2,2 % |
| 10–20 % | 1 019 | 14,0 % | 15,0 % |
| 20–30 % | 471 | 24,4 % | 25,9 % |
| 30–40 % | 473 | 35,5 % | 43,6 % |
| 40–50 % | 571 | 44,9 % | 42,0 % |
| 50–60 % | 217 | 53,8 % | 51,2 % |
| 60–70 % | 122 | 64,2 % | 70,5 % |
| 70–80 % | 132 | 75,5 % | 74,2 % |
| 80–90 % | 207 | 85,0 % | 85,5 % |
| 90–100 % | 2 284 | 98,6 % | 99,2 % |

Les probabilités sont **bien calibrées** (écart de quelques points au plus) : on peut les afficher
telles quelles à l'utilisateur, sans recalibrage.

### Par profil

| Profil | Jours de test | Baisse réelle | Probabilité moyenne | Exactitude |
|---|---|---|---|---|
| PROMO_HEBDO | 1 683 | 57,2 % | 55,5 % | 99,6 % |
| TENDANCE_HAUSSE | 693 | 0,1 % | 3,1 % | 99,9 % |
| TENDANCE_BAISSE | 1 287 | 98,8 % | 96,1 % | 97,7 % |
| HAUSSE_TEMPORAIRE | 1 584 | 24,5 % | 25,3 % | 92,4 % |
| PROMO_MENSUELLE | 792 | 23,0 % | 23,4 % | 87,1 % |
| PALIERS | 1 683 | 12,5 % | 13,3 % | 86,2 % |
| MARCHE_ALEATOIRE | 1 188 | 43,5 % | 39,4 % | **55,6 %** |

Sur la marche aléatoire, le modèle est à peine meilleur que le hasard : c'est attendu et rassurant
(une baisse y est imprévisible par construction ; un modèle qui « réussirait » ici aurait triché).
Sur les paliers, il donne une probabilité faible et juste (≈ 13 %) sans pouvoir dater le changement.

### Variables les plus utiles (gain)

| Variable | Importance |
|---|---|
| `drops_30` (baisses sur 30 jours) | 27,8 % |
| `pos_min30` (écart au plus bas 30 j) | 11,3 % |
| `vol_30` | 8,9 % |
| `zscore_30` (US23) | 8,2 % |
| `ret_3` | 8,2 % |
| `pos_max30` | 6,8 % |
| autres (8 variables) | 28,8 % |

## 5. Explication de chaque prédiction

La route `POST /ml/drop-probability` renvoie, en plus de la probabilité, les **3 raisons principales**
calculées avec les contributions SHAP d'XGBoost (`pred_contribs`), traduites en français :

Sortie réelle pour un produit à 99,90 € en promotion à 84,90 € chaque week-end, interrogé un jeudi :

```json
{"probability": 0.993, "level": "FORTE",
 "reasons": [
   {"feature": "vol_30",    "text": "variations quotidiennes de ±8,6 % sur 30 jours",     "effect": "HAUSSE"},
   {"feature": "pos_min30", "text": "prix 17,7 % au-dessus de son plus bas sur 30 jours", "effect": "HAUSSE"},
   {"feature": "drops_30",  "text": "4 baisses de prix sur les 30 derniers jours",        "effect": "HAUSSE"}]}
```

Et pour un produit stable à 59,90 € passé à 69,90 € depuis 4 jours, **sans baisse dans son passé** :
probabilité **0,246 (faible)** — le prix est 16,7 % au-dessus de sa médiane (pousse vers la hausse),
mais le produit n'a jamais baissé sur 30 jours et son prix ne bouge plus (poussent vers la baisse).
Le modèle reste prudent faute d'avoir vu ce produit redescendre.

Niveaux affichés : **forte** ≥ 60 %, **moyenne** 30–60 %, **faible** < 30 %.

## 6. Note technique : pas de scikit-learn

Sur le poste de développement, **Windows App Control** bloque une DLL de scikit-learn
(« Une stratégie de contrôle d'application a bloqué ce fichier »). Plutôt que de contourner cette
protection, le module n'utilise pas scikit-learn : XGBoost par son API native, régression logistique
avec statsmodels, et métriques (AUC ROC par la statistique de Mann-Whitney, AUC PR, Brier, log loss)
calculées avec numpy/scipy et vérifiées par des tests.

## 7. Limites

- **Données synthétiques** : les performances réelles seront plus basses ; ré-entraîner sur les relevés
  réels dès que l'historique le permet (même commande, autre source de données).
- Le seuil de 2 % et l'horizon de 7 jours sont fixés à l'entraînement (métadonnées du modèle).
- Le modèle ne connaît pas les événements externes (soldes nationales, Black Friday).
