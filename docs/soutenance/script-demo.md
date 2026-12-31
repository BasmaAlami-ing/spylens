# SpyLens : script de démonstration (5 minutes)

Démonstration entièrement locale : la plateforme tourne dans Docker et les données viennent du
jeu de démonstration. Internet n'est nécessaire que pour recevoir l'email d'alerte (étape 5) et
montrer GitHub Actions (étape 7).

- **Boutiques fictives** : TechMarket, ElectroPlus et Numériko, 15 produits high-tech suivis depuis 90 jours
- **Compte** : le vôtre, pour recevoir les emails d'alerte sur votre téléphone pendant la démonstration

> **Astuce Gmail** : créez un compte SpyLens dédié à la soutenance avec l'adresse
> `votre.adresse+soutenance@gmail.com`. Gmail livre ces emails dans votre boîte habituelle, et ce compte
> ne contient que la démonstration : les chiffres du tableau de bord sont exactement ceux de ce script.

---

## Préparation

### La veille

1. Démarrer Docker Desktop et attendre « Engine running ».
2. À la racine du projet :
   ```powershell
   docker compose up -d --build
   ```
3. Si besoin, créer le compte : <http://localhost:5173> → « Créer un compte ».
4. Charger la démonstration dans ce compte :
   ```powershell
   powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1 -Email votre.adresse+soutenance@gmail.com
   ```
5. **Tester les emails** : tableau de bord → **Historique des alertes** → « ✉ Envoyer un email de test ».
   L'email doit arriver en quelques secondes. Sinon, vérifier `MAIL_PASSWORD` dans `.env`
   (mot de passe d'application Gmail), puis `docker compose up -d`.
6. Installer l'extension Chrome (« Charger l'extension non empaquetée » sur `spylens-extension/dist`)
   et s'y connecter avec le même compte.
7. Facultatif, pour voir arriver des emails tout seuls : activer le **marché vivant**
   (`SPYLENS_DEMO_MARKET=10` dans `.env`, puis `docker compose up -d`). **Le couper avant la soutenance**
   (`SPYLENS_DEMO_MARKET=0`, puis `docker compose up -d`) : il change les prix toutes les 10 minutes.
8. Faire une répétition complète, chronomètre en main. **Recharger ensuite la démonstration** (étape 4) :
   les changements de prix simulés pendant la répétition sont effacés.
9. Prendre une capture de la page GitHub Actions (5 jobs verts) au cas où internet manquerait.

### 30 minutes avant

1. Docker Desktop démarré, puis `docker compose up -d`.
2. **Recharger la démonstration** (commande de l'étape 4). Les dates sont recalculées à chaque
   chargement : « les 7 derniers jours » correspondent bien au jour de la soutenance.
3. Ouvrir ces onglets dans Chrome, zoom à 125 % pour le vidéoprojecteur :
   1. <http://localhost:5173/demo/index.html> (les trois boutiques fictives)
   2. <http://localhost:5173/demo/techmarket/casque-sony-wh-1000xm5.html> (fiche produit TechMarket)
   3. <http://localhost:5173> (tableau de bord, connecté)
   4. La page **Actions** du dépôt GitHub
4. Téléphone à portée de main, notifications Gmail activées. Couper les notifications de l'ordinateur
   (Windows : mode « Ne pas déranger »).

---

## Déroulé

| Temps | Étape |
|---|---|
| 0:00 | 1. Le problème et la solution |
| 0:30 | 2. L'extension Chrome sur une boutique concurrente |
| 1:30 | 3. La vue d'ensemble du tableau de bord |
| 2:10 | 4. Courbe de prix et comparatif |
| 2:50 | 5. En direct : le concurrent baisse son prix, l'email arrive |
| 3:30 | 6. Historique des alertes et export Excel |
| 4:00 | 7. Qualité : tests, CI, Docker |
| 4:40 | 8. Conclusion |

### 1. Le problème et la solution (0:00 → 0:30)

> « Un e-commerçant doit surveiller les prix de ses concurrents. À la main, c'est long et on rate
> les promotions. SpyLens surveille les boutiques concurrentes, détecte chaque changement de prix
> ou de stock, envoie des alertes et aide à choisir le bon moment pour agir. »

Montrer l'onglet 1 : trois boutiques concurrentes, fictives pour la démonstration, qui vendent les mêmes
produits.

### 2. L'extension Chrome (0:30 → 1:30)

Onglet 2, fiche du casque Sony chez TechMarket.

1. Ouvrir l'extension SpyLens, cliquer sur **Analyser** : titre, image, prix (319,99 €) et stock sont lus
   sur la page.
   > « L'extension lit les données structurées de la page, comme le ferait Google. »
2. Cliquer sur **Suivre** : le produit est déjà suivi, son historique de 90 jours s'affiche.
3. Montrer le **prix anormal** : 299,99 € il y a 3 semaines, 17 % sous le prix habituel.
   > « Une promotion inhabituelle, détectée par un z-score robuste : médiane et écart absolu médian. »
4. Montrer la **prévision** sur 7 jours (ARIMA), la **probabilité de baisse** (XGBoost) et la
   **comparaison** : TechMarket est la moins chère (319,99 €).

### 3. Vue d'ensemble du tableau de bord (1:30 → 2:10)

Onglet 3, page **Vue d'ensemble**, période **7 j**.

- 15 produits suivis, 17 changements cette semaine (13 baisses, 3 hausses, 1 retour en stock,
  1 prix anormal), 8 alertes actives, 3 boutiques.
- **Activité des concurrents** : la courbe des changements jour par jour, avec le jour le plus actif.
- **À voir en premier** : les dernières baisses et hausses les plus fortes ; un clic ouvre la courbe du produit.
- Dans **Derniers changements**, montrer le Dyson V15 à **64,90 €** au lieu de 649 € chez TechMarket.
  > « Probablement une erreur de prix du concurrent : SpyLens l'a signalée tout de suite. »

### 4. Courbe de prix et comparatif (2:10 → 2:50)

1. **Courbe de prix**, casque Sony · techmarket.example, période **30 j** : les baisses détectées.
2. **Prédiction**, iPhone 15 128 Go · electroplus.example : la courbe continue en pointillés sur 7 jours.
   > « Le prix baisse régulièrement depuis un mois. ARIMA prolonge la pente : environ −1,6 % à J+7. XGBoost
   > donne une probabilité de baisse forte, environ 98 %, et explique pourquoi : 10 baisses en 30 jours. »

   Puis le casque Sony · numeriko.example : une promotion revient chaque semaine, la prochaine est attendue
   (probabilité forte, environ 94 %). Les chiffres exacts dépendent du jour du chargement de la démo.
3. **Comparer les boutiques →**, puis l'**iPhone 15 128 Go** :
   > « Les titres diffèrent d'une boutique à l'autre. SpyLens rapproche les produits, mais refuse le
   > 256 Go de Numériko : même nom, stockage différent. »

### 5. En direct : le concurrent baisse son prix (2:50 → 3:30)

Revenir sur **Courbe de prix**, casque Sony · techmarket.example. Montrer la carte **Alertes email** :
l'alerte « Baisse de prix ≥ 5 % » est active (créée automatiquement quand on suit un produit). Descendre
jusqu'au panneau **Mode démonstration**.

1. Saisir **279,99** et cliquer sur **Appliquer le changement**.
   > « Je joue le concurrent : TechMarket baisse son casque de 12,5 %. »
2. Le panneau affiche « Détecté : Baisse de prix. 1 alerte déclenchée : email envoyé. » et la courbe
   descend.
3. Montrer le téléphone : l'email « 📉 Baisse de prix : Casque Sony WH-1000XM5 Noir » arrive, avec
   l'ancien prix barré, le nouveau prix, la variation et le bouton « Voir dans SpyLens ».
   > « C'est exactement le chemin d'un vrai relevé : détection, alerte, email. Le mode démonstration ne
   > fait que remplacer la lecture de la page du concurrent. »

### 6. Historique des alertes et export Excel (3:30 → 4:00)

1. **Historique des alertes** : la nouvelle alerte est en tête, avant les 10 de la démonstration.
   Filtrer sur **Prix anormal**.
2. **Export CSV** : télécharger l'historique d'un produit et l'ouvrir dans Excel (accents, virgule
   décimale et dates françaises corrects).

### 7. Qualité (4:00 → 4:40)

Onglet 4, GitHub Actions (ou la capture de la veille).

> « 331 tests automatiques : 198 pour l'API, 79 pour le moteur Python, 54 pour le tableau de bord.
> 91 % des lignes de l'API sont couvertes. À chaque push, 5 jobs vérifient tout le projet, jusqu'au
> démarrage complet de la plateforme Docker et au chargement de la démonstration. »

Montrer l'exécution rouge de la branche `ci-demo-echec` : un test volontairement faux a été détecté.
Rappeler que toute la plateforme démarre avec une seule commande, `docker compose up -d`.

### 8. Conclusion (4:40 → 5:00)

> « SpyLens couvre toute la chaîne : collecte, détection, alertes par email, aide à la décision, avec un
> projet testé et déployable en une commande. Prochaines étapes : les notifications du navigateur et
> davantage de types de boutiques. »

---

## Plan de secours

| Problème | Solution |
|---|---|
| Les prix ont changé tout seuls | Le marché vivant est resté activé : `SPYLENS_DEMO_MARKET=0` dans `.env`, `docker compose up -d`, puis recharger la démonstration. |
| L'email n'arrive pas | Regarder dans les spams. Sinon, montrer l'alerte dans l'**Historique des alertes** : elle est enregistrée même sans email. Tester avec « ✉ Envoyer un email de test », qui affiche la cause de l'échec. |
| Pas d'internet | Tout fonctionne en local, sauf l'email et GitHub Actions : montrer l'historique des alertes et la capture de la veille. |
| Le tableau de bord affiche « Impossible de joindre l'API » | L'API démarre environ 30 s après la base : attendre, puis vérifier `docker compose ps` (le service `backend` doit être « Up »). |
| L'extension ne s'ouvre pas ou n'affiche rien | Faire la démonstration depuis le tableau de bord : la courbe et le comparatif montrent les mêmes données. |
| Les chiffres ne correspondent pas au script | La démonstration a été chargée un autre jour, ou le compte suit aussi d'autres produits : recharger la démonstration, idéalement dans un compte dédié (astuce Gmail en haut). |
| Docker ne démarre pas | Lancer le projet sans Docker (README, section « Développement sans Docker ») et charger la démonstration dans MySQL. |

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
- **Le mode démonstration n'est-il pas un raccourci ?** Il remplace seulement la lecture de la page du
  concurrent : le reste (détection, prix anormal, alertes, emails) est le code de production. Il ne
  touche jamais les vraies boutiques et se coupe avec `SPYLENS_DEMO=false`.
- **Sécurité ?** Mots de passe hachés avec BCrypt, authentification par jeton JWT, secrets dans
  `.env` (jamais commité), base MySQL non exposée hors de Docker.
- **Respect des sites surveillés ?** Le moteur respecte `robots.txt`, limite son rythme de requêtes
  et réessaie poliment en cas d'erreur 429 ou 503.
