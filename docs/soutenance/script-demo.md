# SpyLens : script de démonstration (5 minutes)

Démonstration entièrement locale : la plateforme tourne dans Docker et les données viennent du
jeu de démonstration. Internet n'est nécessaire que pour montrer GitHub Actions (étape 6).

- **Compte** : `demo@spylens.test` / `spylens-demo`
- **Boutiques fictives** : TechMarket, ElectroPlus et Numériko, 15 produits high-tech suivis depuis 90 jours

---

## Préparation

### La veille

1. Démarrer Docker Desktop et attendre « Engine running ».
2. À la racine du projet :
   ```powershell
   docker compose up -d --build
   ```
3. Charger la démonstration :
   ```powershell
   powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1
   ```
4. Installer l'extension Chrome (« Charger l'extension non empaquetée » sur `spylens-extension/dist`)
   et s'y connecter avec le compte de démonstration.
5. Faire une répétition complète, chronomètre en main.
6. Prendre une capture de la page GitHub Actions (5 jobs verts) au cas où internet manquerait.

### 30 minutes avant

1. Docker Desktop démarré, puis `docker compose up -d`.
2. **Recharger la démonstration** (même commande qu'à l'étape 3 de la veille). Les dates sont
   recalculées à chaque chargement : « les 7 derniers jours » correspondent bien au jour de la soutenance.
3. Ouvrir ces onglets dans Chrome, zoom à 125 % pour le vidéoprojecteur :
   1. <http://localhost:5173/demo/techmarket/casque-sony-wh-1000xm5.html> (page produit TechMarket)
   2. <http://localhost:5173> (dashboard, connecté avec le compte de démonstration)
   3. <http://localhost:8080/swagger-ui.html> (documentation de l'API, en réserve)
   4. La page **Actions** du dépôt GitHub
4. Couper les notifications (Windows : mode « Ne pas déranger »).

---

## Déroulé

| Temps | Étape |
|---|---|
| 0:00 | 1. Le problème et la solution |
| 0:30 | 2. L'extension Chrome sur une page produit |
| 1:45 | 3. La vue d'ensemble du dashboard |
| 2:30 | 4. Courbe de prix et comparatif |
| 3:30 | 5. Alertes et export Excel |
| 4:15 | 6. Qualité : tests, CI, Docker |
| 4:45 | 7. Conclusion |

### 1. Le problème et la solution (0:00 → 0:30)

> « Un e-commerçant doit surveiller les prix de ses concurrents. À la main, c'est long et on rate
> les promotions. SpyLens surveille les boutiques concurrentes, détecte chaque changement de prix
> ou de stock, envoie des alertes et aide à choisir le bon moment pour agir. »

Montrer le schéma du README : extension Chrome et dashboard → API Spring Boot → MySQL et moteur
Python (extraction et Machine Learning).

### 2. L'extension Chrome (0:30 → 1:45)

Onglet 1, page du casque Sony chez TechMarket.

1. Ouvrir l'extension SpyLens, cliquer sur **Analyser** : titre, prix (319,99 €) et stock sont lus
   sur la page.
   > « L'extension lit les données structurées de la page, comme le ferait Google. »
2. Cliquer sur **Suivre** : le produit est déjà suivi, son historique de 90 jours s'affiche.
3. Montrer la courbe et le **prix anormal** : 299,99 € il y a 3 semaines, soit 17 % sous le prix
   habituel.
   > « Une promotion inhabituelle, détectée par un z-score robuste : médiane et écart absolu
   > médian, qui ne se laissent pas tromper par une valeur aberrante. »
4. Montrer la **prévision** sur 7 jours (modèle ARIMA) et la **probabilité de baisse** (XGBoost).
   > « Faut-il attendre pour acheter ou baisser son prix ? Le modèle estime la probabilité d'une
   > baisse d'au moins 2 % dans les 7 jours. »
5. Montrer la **comparaison** : le même casque chez les 3 boutiques. Numériko est la moins chère
   (309,90 €).

### 3. Vue d'ensemble du dashboard (1:45 → 2:30)

Onglet 2, page **Vue d'ensemble**, période **7 j**.

- 15 produits suivis, 14 changements cette semaine (11 baisses, 2 hausses, 1 retour en stock,
  1 prix anormal), 8 alertes actives, 3 boutiques.
- Dans **Derniers changements**, montrer le Dyson V15 à **64,90 €** au lieu de 649 € chez TechMarket.
  > « Probablement une erreur de prix du concurrent. SpyLens l'a signalée en quelques minutes :
  > c'est le genre d'opportunité à ne pas rater. »

### 4. Courbe de prix et comparatif (2:30 → 3:30)

1. **Courbe de prix**, casque Sony, période **90 j** : la baisse régulière et les baisses détectées.
2. Cliquer sur **Comparer les boutiques →**, puis passer sur l'**iPhone 15 128 Go** dans le comparatif.
   > « Les titres diffèrent d'une boutique à l'autre. SpyLens rapproche les produits par
   > similarité de titre, mais refuse le modèle 256 Go de Numériko : même nom, stockage différent. »
3. Passer sur la **Switch OLED** : deux boutiques au même meilleur prix, toutes deux mises en avant.

### 5. Alertes et export Excel (3:30 → 4:15)

1. **Historique des alertes** : 13 alertes déclenchées. Filtrer sur le type **Prix anormal**.
   > « Chaque alerte est envoyée par email. L'utilisateur choisit le type de changement et, pour
   > les baisses, un seuil en pourcentage. »
2. **Export CSV** : télécharger l'historique d'un produit et l'ouvrir dans Excel. Accents, virgule
   décimale et dates au format français s'affichent directement.

### 6. Qualité (4:15 → 4:45)

Onglet 4, GitHub Actions (ou la capture prise la veille).

> « 258 tests automatiques : 164 pour l'API, 79 pour le moteur Python, 15 pour le dashboard.
> 87 % des lignes de l'API sont couvertes. À chaque push, 5 jobs vérifient tout le projet, jusqu'au
> démarrage complet de la plateforme Docker. »

Montrer l'exécution rouge de la branche `ci-demo-echec` : un test volontairement faux a bien été
détecté. Puis rappeler que toute la plateforme démarre avec une seule commande,
`docker compose up -d`.

### 7. Conclusion (4:45 → 5:00)

> « SpyLens couvre toute la chaîne : collecte, détection, alertes, aide à la décision, avec un
> projet testé et déployable en une commande. Prochaines étapes : les alertes Telegram (US18)
> et davantage de types de boutiques. »

---

## Plan de secours

| Problème | Solution |
|---|---|
| Pas d'internet | Tout fonctionne en local. Pour GitHub Actions, montrer la capture prise la veille. |
| Le dashboard affiche « Impossible de joindre l'API » | L'API démarre environ 30 s après la base : attendre, puis vérifier `docker compose ps` (le service `backend` doit être « Up »). |
| L'extension ne s'ouvre pas ou n'affiche rien | Faire la démonstration depuis le dashboard : la courbe et le comparatif montrent les mêmes données. |
| Les chiffres de la semaine ne correspondent pas | La démonstration a été chargée un autre jour : la recharger. |
| Docker ne démarre pas | Lancer le projet sans Docker (README, section « Développement sans Docker »), puis charger la démonstration dans MySQL avec `mysql -u root -p spylens -e "source demo/donnees-demo.sql"`. |

Dans les journaux de l'API (`docker compose logs backend`), des lignes « échec extraction » pour les
pages `localhost:5173/demo/...` sont normales : depuis Docker, le moteur ne peut pas ouvrir les pages
des boutiques fictives. Les données de démonstration restent intactes.

---

## Questions probables du jury

- **Pourquoi ARIMA plutôt que Prophet ?** Les historiques sont courts (quelques semaines) et sans
  saisonnalité annuelle. ARIMA s'adapte mieux, et il a battu la prévision naïve en validation
  (erreur moyenne de 2,27 % contre 2,57 %). Voir `docs/ml/US24-prevision-prix.md`.
- **Pourquoi XGBoost pour la probabilité de baisse ?** Il gère bien des variables hétérogènes
  (tendance, écart à la médiane, ancienneté du dernier changement) et ses contributions (SHAP)
  expliquent chaque prédiction. Voir `docs/ml/US25-probabilite-baisse.md`.
- **Comment éviter les fausses alertes de prix anormal ?** Le z-score robuste, un écart minimal de
  10 %, et un prix déjà vu plusieurs fois n'est plus anormal. Voir `docs/ml/US23-detection-anomalies.md`.
- **Sécurité ?** Mots de passe hachés avec BCrypt, authentification par jeton JWT, secrets dans
  `.env` (jamais commité), base MySQL non exposée hors de Docker.
- **Respect des sites surveillés ?** Le moteur respecte `robots.txt`, limite son rythme de requêtes
  et réessaie poliment en cas d'erreur 429 ou 503.
