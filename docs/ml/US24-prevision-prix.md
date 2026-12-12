# US24 — Prévision du prix à court terme (ARIMA)

> En tant qu'utilisateur, je veux une prévision du prix (Prophet ou ARIMA) afin d'anticiper les baisses.
>
> Critères : la prévision couvre les 7 prochains jours ; elle est comparée à une prévision naïve
> (dernier prix connu) ; l'erreur moyenne (MAE) est documentée.

## 1. Pourquoi ARIMA plutôt que Prophet

| | ARIMA (statsmodels) | Prophet |
|---|---|---|
| Historique nécessaire | quelques semaines | des mois ou des années (saisons annuelles) |
| Horizon de 7 jours | adapté | souvent pas meilleur qu'un modèle simple |
| Temps d'entraînement | ~1 s pour la grille complète d'un produit | 0,5 à 2 s par modèle |
| Installation | légère | embarque CmdStan (image Docker plus lourde) |

SpyLens a des prix quotidiens sur quelques semaines et prévoit 7 jours : ARIMA est le bon outil.
Prophet deviendrait intéressant avec un an d'historique et des saisons marquées (soldes, Noël).

## 2. Architecture

```
Extension ──GET /products/{id}/forecast──▶ Spring Boot ──POST /ml/forecast──▶ Python (FastAPI)
                                            (relevés MySQL)                 spylens/ml/forecast.py
```

Spring lit les relevés du produit, les envoie au service Python avec la date du jour, et renvoie la
prévision, la prévision naïve, la variation attendue et la tendance (baisse / hausse / stable).

## 3. Méthode (`spylens/ml/forecast.py`)

1. **Un prix par jour.** Le planificateur n'enregistre un relevé que si le prix change : on reconstruit
   la série quotidienne en reportant le dernier prix connu jusqu'à aujourd'hui (le dernier relevé
   d'une journée fait foi). On garde les 90 derniers jours.
2. **Différenciation `d`** (comme `auto.arima`) : `d = 0` seulement si deux tests concluent à la
   stationnarité — KPSS ne la rejette pas (p ≥ 5 %) **et** ADF rejette la racine unitaire (p < 5 %).
   Sinon `d = 1`.
3. **Ordres `p` et `q`** de 0 à 2, plus une dérive (tendance linéaire) quand `d = 1` :
   jusqu'à 18 modèles ; on écarte ceux qui n'ont pas convergé et on les classe par **AIC**.
4. **Garde-fou** : on prend le meilleur AIC dont la prévision reste plausible
   (entre 0,5 × le minimum et 1,5 × le maximum de l'historique).
5. **Sortie** : 7 jours, avec un intervalle de confiance à 80 %.

**Repli sur la prévision naïve** (le dernier prix, répété 7 jours) avec la raison affichée : historique
de moins de 14 jours, prix constant, ou aucun modèle convergé et plausible.

## 4. Protocole d'évaluation

`python -m spylens.ml.backtest` (environ 2 min 30 sur 8 cœurs).

**Jeu de test** synthétique, reproductible (graine 42) : 100 produits × 90 jours, prix de 10 € à 500 €.

| Profil | Part | Comportement |
|---|---|---|
| PALIERS | 30 % | prix fixe avec 1 à 3 changements de tarif (±5 à 20 %) |
| MARCHE_ALEATOIRE | 30 % | variation quotidienne aléatoire (±1 %) |
| TENDANCE | 20 % | hausse ou baisse régulière (±0,3 %/jour) + bruit |
| PROMO_HEBDO | 20 % | -15 % du vendredi au dimanche chaque semaine |

**Validation à origine glissante** : chaque série est coupée aux jours 60, 67, 74 et 81 ; le modèle
ne voit que le passé, prévoit 7 jours, et on compare aux vrais prix. Soit **400 prévisions**,
**2 800 jours prévus**.

**Mesures** : MAE = moyenne de |prévision − prix réel|, en € et en % du prix réel (les prix allant de
10 € à 500 €, la MAE en € est dominée par les produits chers ; la MAE en % les traite à égalité).

## 5. Résultats

| | MAE (€) | MAE (% du prix) |
|---|---|---|
| **ARIMA** | **2,10 €** | **2,27 %** |
| Naïve (dernier prix connu) | 2,36 € | 2,57 % |

**ARIMA réduit l'erreur de 11 %** par rapport à la prévision naïve (MAE en % du prix).
10 prévisions sur 400 se sont repliées sur la naïve (prix constant ou modèle non plausible).

### Par profil

| Profil | Prévisions | MAE % ARIMA | MAE % naïve | ARIMA meilleur | Égalité |
|---|---|---|---|---|---|
| PALIERS | 136 | 1,20 % | **0,91 %** | 1 | 114 |
| MARCHE_ALEATOIRE | 92 | **1,67 %** | 1,69 % | 29 | 39 |
| TENDANCE | 92 | **0,40 %** | 1,40 % | 91 | 0 |
| PROMO_HEBDO | 80 | **6,95 %** | 7,76 % | 23 | 0 |

### Par horizon (MAE en % du prix)

| | J+1 | J+2 | J+3 | J+4 | J+5 | J+6 | J+7 |
|---|---|---|---|---|---|---|---|
| ARIMA | 1,39 | 1,75 | 2,30 | 2,59 | 2,98 | 2,42 | 2,49 |
| Naïve | 0,42 | 0,61 | 4,36 | 4,56 | 4,79 | 1,54 | 1,72 |

Les dates de départ tombent toujours le même jour de la semaine : pour la naïve, J+3 à J+5 sont les
jours de promotion hebdomadaire (grosse erreur), J+1 et J+2 des jours normaux (petite erreur).

### Lecture

- **Tendances** : c'est là qu'ARIMA apporte le plus (erreur divisée par 3,5) : le modèle avec dérive
  prolonge la pente, la naïve reste au dernier prix.
- **Prix à paliers** : la naïve est imbattable entre deux changements de tarif (prix identique) et
  aucun modèle ne peut prévoir la date d'un changement. ARIMA fait un peu moins bien (1,20 % contre
  0,91 %) quand il « lisse » un palier récent.
- **Marche aléatoire** : égalité. Par définition, le meilleur prédicteur d'une marche aléatoire est
  le dernier prix : ARIMA retrouve d'ailleurs souvent le modèle (0,1,0), qui est la naïve.
- **Promotions hebdomadaires** : légèrement mieux, mais l'erreur reste élevée : ARIMA sans saisonnalité
  ne sait pas que la promotion revient chaque vendredi.

## 6. Ce que la première version faisait mal

La première version (KPSS seul, pas de garde-fou) donnait une MAE de **5,98 %, pire que la naïve**.
L'analyse des pires cas a montré :

1. **2 modèles divergents** (estimation non convergée) qui prévoyaient 6 461 € puis 0 € en alternance,
   ou 0 € partout : 2 prévisions sur 400 suffisaient à faire exploser la moyenne.
   → on écarte les modèles non convergés et on vérifie que la prévision est plausible.
2. **Des prix à paliers jugés « stationnaires » par KPSS** : ARIMA ramenait le prix vers la moyenne des
   90 jours (128 € prévus alors que le dernier prix était 119 €).
   → `d = 0` seulement si KPSS **et** ADF concluent à la stationnarité.

Ces deux corrections sont génériques (elles ne dépendent pas du jeu de test) ; elles ont fait passer la
MAE de 5,98 % à 2,27 %.

## 7. Limites et pistes

- **Données synthétiques** : à refaire sur les relevés réels quand il y aura 2 à 3 mois d'historique.
- **Saisonnalité hebdomadaire** : un SARIMA (saison de 7 jours) améliorerait le profil PROMO_HEBDO.
- **Changements de tarif** : imprévisibles par nature ; la prévision ne remplace pas l'alerte de baisse.
- **Intervalle à 80 %** : il est large sur les prix à paliers, ce qui est honnête (on ne sait pas quand
  le prochain changement arrivera).
