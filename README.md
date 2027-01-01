# SpyLens : veille concurrentielle e-commerce

[![CI/CD](https://github.com/BasmaAlami-ing/spylens/actions/workflows/ci.yml/badge.svg)](https://github.com/BasmaAlami-ing/spylens/actions/workflows/ci.yml)

SpyLens surveille les prix et les stocks des boutiques concurrentes, détecte les changements,
envoie des alertes et aide à décider du bon moment pour agir (prévision et probabilité de baisse).

| Composant | Dossier | Technologie | Port |
|---|---|---|---|
| Moteur d'extraction + Machine Learning | [`spylens/`](spylens/) | Python 3.12, FastAPI, statsmodels, XGBoost | 8000 |
| API | [`spylens-backend/`](spylens-backend/) | Java 21, Spring Boot 3, MySQL 8 | 8080 |
| Tableau de bord | [`spylens-dashboard/`](spylens-dashboard/) | React 18, Vite, Recharts | 5173 |
| Extension Chrome | [`spylens-extension/`](spylens-extension/) | React 18, Manifest V3 | — |

```
Extension Chrome ─┐
                  ├─▶ API Spring Boot ──▶ MySQL
Dashboard web ────┘        │
                           └──▶ Moteur Python (extraction, ARIMA, XGBoost)
```

## Équipe

Projet de fin d'année réalisé en binôme par :

- **Basma Alami** ([@BasmaAlami-ing](https://github.com/BasmaAlami-ing))
- **Ismail Boubarad** ([@IsmailBoubarad](https://github.com/IsmailBoubarad))

Nous travaillons ensemble sur le même poste : les commits sont envoyés depuis le compte de Basma.

## Fonctionnalités

| Fonctionnalité | User stories |
|---|---|
| Extraction du titre, du prix, du stock et des variantes d'une page produit (Shopify et sites génériques) | US01 à US04 |
| Comptes utilisateurs (inscription depuis le tableau de bord ou l'extension), connexion par jeton JWT, API documentée (Swagger) | US05 à US08 |
| Extension Chrome : analyser une page, suivre un produit, voir son historique | US09 à US13 |
| Relecture automatique des produits suivis, détection des baisses, hausses et ruptures | US14, US15 |
| Alertes par email (mises en page, avec email de test) : créées automatiquement au suivi d'un produit, réglables dans l'extension et le tableau de bord, activables et désactivables | US16, US17, US19 |
| Boutiques concurrentes suivies, comparaison des prix entre boutiques, rapprochement des produits | US20 à US22 |
| Prix anormaux, prévision du prix (ARIMA), probabilité de baisse (XGBoost) | US23 à US25 |
| Tableau de bord : vue d'ensemble, courbe de prix avec prévision sur 7 jours et probabilité de baisse, comparatif, historique des alertes | US26 à US29 |
| Export CSV pour Excel | US30 |
| Plateforme complète avec Docker, tests et intégration continue, démonstration (boutiques fictives, mode démonstration) | US31 à US33 |

Les alertes Telegram (US18) ne sont pas réalisées : le canal existe dans le modèle de données, mais
seules les alertes par email sont envoyées.

## Démarrage rapide avec Docker (recommandé)

Prérequis : [Docker Desktop](https://www.docker.com/products/docker-desktop/) démarré.

**1. Créer le fichier de configuration**

```powershell
copy .env.example .env
```

**2. Compléter `.env`** : remplacer les valeurs `a-changer` (mots de passe MySQL, `JWT_SECRET` d'au moins
32 caractères). Pour recevoir les emails d'alerte, renseigner `MAIL_PASSWORD` avec un
[mot de passe d'application Gmail](https://myaccount.google.com/apppasswords). `.env` est ignoré par Git.

**3. Tout lancer en une commande**

```powershell
docker compose up -d --build
```

Le premier lancement télécharge les images (environ 1,5 Go) puis construit les trois applications ;
compter quelques minutes. Les suivants prennent quelques secondes.

| Service | Adresse |
|---|---|
| Tableau de bord | http://localhost:5173 |
| API + documentation Swagger | http://localhost:8080/swagger-ui.html |
| Moteur Python (documentation) | http://localhost:8000/docs |

La base MySQL n'est pas exposée sur la machine : l'API y accède par le réseau interne de Docker.
Les données sont conservées dans le volume `spylens_db-data`.

### Installer sans compiler (images déjà prêtes)

Le pipeline CI/CD publie les images Docker de chaque version testée. Pour les utiliser sur un autre PC,
sans rien construire, après avoir créé et complété `.env` :

```powershell
docker compose -f docker-compose.prod.yml up -d
```

L'extension Chrome prête à installer (fichier zip) est sur la page
[Releases](https://github.com/BasmaAlami-ing/spylens/releases). Cette installation a sa propre base de
données et utilise les mêmes ports : arrêter d'abord l'autre avec `docker compose down`. Pour y charger la
démonstration, lancer d'abord `$env:COMPOSE_FILE = "docker-compose.prod.yml"` dans le même terminal.

### Commandes utiles

| Action | Commande |
|---|---|
| État des services | `docker compose ps` |
| Journaux de l'API | `docker compose logs -f backend` |
| Arrêter (données conservées) | `docker compose down` |
| Reconstruire après une modification | `docker compose up -d --build` |
| Tout effacer, base comprise | `docker compose down -v` |

### Créer la plateforme avec Terraform

Le dossier [`infra/`](infra/README.md) décrit la même plateforme avec Terraform (réseau, volume, base MySQL,
Adminer et les trois applications), pour trois environnements : dev, recette et prod. Elle utilise d'autres
ports que Docker Compose (tableau de bord sur `http://localhost:5273`) et sa propre base.

### Installer l'extension Chrome

```powershell
cd spylens-extension
npm install
npm run build
```

Puis dans Chrome : `chrome://extensions` → activer le **Mode développeur** → **Charger l'extension non
empaquetée** → choisir le dossier `spylens-extension/dist`. L'extension appelle l'API sur
`http://localhost:8080`.

## Démonstration

Un jeu de données prêt à présenter se charge en une commande, la plateforme Docker étant démarrée.

**Dans le compte de démonstration** (`demo@spylens.test` / `spylens-demo`, créé s'il n'existe pas) :

```powershell
powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1
```

**Dans votre propre compte** (créé au préalable avec « Créer un compte ») ; vous recevez alors les
emails d'alerte à votre adresse :

```powershell
powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1 -Email votre.adresse@gmail.com
```

Sous Linux ou macOS : `sh demo/charger-demo.sh` ou `sh demo/charger-demo.sh votre.adresse@gmail.com`.

- **Contenu** : 3 boutiques concurrentes fictives (TechMarket, ElectroPlus, Numériko) et 15 produits
  high-tech avec 90 jours d'historique. Les données couvrent baisses et hausses de prix, une rupture
  de stock, une promotion inhabituelle, une erreur de prix (Dyson à 64,90 € au lieu de 649 €), des
  produits vendus dans plusieurs boutiques, 9 alertes et 10 alertes déjà déclenchées. Deux produits
  montrent une prédiction marquée : l'iPhone 15 chez ElectroPlus (baisse régulière : prévision en baisse,
  probabilité de baisse forte) et le casque Sony chez Numériko (promotion chaque semaine).
- **Boutiques fictives** : <http://localhost:5173/demo/index.html>. Chaque boutique a son identité,
  une page d'accueil et des fiches produit complètes (illustrations originales, prix, stock,
  caractéristiques, avis). Ouvrir l'extension sur une fiche montre l'historique, la prévision et la
  comparaison sans connexion internet.
- **Relançable** : seules les données de démonstration sont remplacées ; le compte, son mot de passe
  et ses vrais produits suivis restent. Les dates sont recalculées pour que l'historique se termine le
  jour même. Une seule copie de la démonstration existe : la charger dans un compte la retire du
  compte précédent.

### Mode démonstration et emails

- **Simuler un changement de prix** : dans le tableau de bord, page **Courbe de prix**, un produit d'une
  boutique fictive affiche le panneau « Mode démonstration ». Le nouveau prix est traité comme un vrai
  relevé : changements détectés, historique des alertes et **vrais emails**. Exemple : casque Sony chez
  TechMarket à 279,99 € → baisse de 12,5 %, l'alerte « baisse d'au moins 5 % » envoie un email.
  Ce mode ne concerne jamais les vraies boutiques ; `SPYLENS_DEMO=false` dans `.env` le coupe.
- **Vérifier l'envoi des emails** : page **Historique des alertes**, bouton « ✉ Envoyer un email de
  test ». Il faut `MAIL_PASSWORD` dans `.env` (mot de passe d'application Gmail).
- **Marché vivant** (désactivé par défaut) : les boutiques fictives changent un prix d'elles-mêmes, comme
  de vrais concurrents, et les emails d'alerte arrivent sans rien faire. Pour l'activer, ajouter
  `SPYLENS_DEMO_MARKET=10` dans `.env` (un changement toutes les 10 minutes) puis `docker compose up -d` ;
  pour le couper, remettre `0`. À couper pendant la soutenance : les chiffres changeraient en direct.

### Alertes email automatiques

Un email part **automatiquement**, sans aucun clic, quand SpyLens détecte un changement sur un produit
qui a une alerte active : relecture des vrais sites toutes les heures (`SCHEDULER_INTERVAL_MS`), mode
démonstration ou marché vivant.

- **Suivre** un produit crée trois alertes par défaut : baisse de prix, retour en stock, prix anormal.
- Elles se règlent dans l'extension (section « M'alerter par email » sous le produit suivi) et dans le
  tableau de bord (carte « Alertes email » de la page **Courbe de prix**) : hausse de prix, rupture de
  stock, seuil de baisse (toute baisse, 5, 10 ou 20 %).
- Sur un vrai site, l'email n'arrive que quand le prix change vraiment, ce qui peut prendre des jours.

Les données sont générées par [`demo/generer_demo.py`](demo/generer_demo.py) (pages :
[`demo/vitrine.py`](demo/vitrine.py)). Le déroulé minute par minute de la soutenance est dans
[`docs/soutenance/script-demo.md`](docs/soutenance/script-demo.md).

> Les pages de démonstration sont à l'adresse `http://localhost:5173`. Si `DASHBOARD_PORT` est
> modifié dans `.env`, l'extension ne les reconnaîtra plus ; le dashboard fonctionne normalement.

## Configuration (`.env`)

| Variable | Rôle |
|---|---|
| `MYSQL_ROOT_PASSWORD`, `MYSQL_USER`, `MYSQL_PASSWORD` | comptes de la base MySQL du conteneur |
| `JWT_SECRET` | clé de signature des tokens de connexion (32 caractères minimum) |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | compte Gmail qui envoie les alertes (vide = pas d'envoi) |
| `SCHEDULER_INTERVAL_MS` | fréquence de relecture des produits suivis (3600000 = 1 h) |
| `SPYLENS_DEMO` | mode démonstration : simuler un changement de prix chez les boutiques fictives (`true` par défaut avec Docker) |
| `SPYLENS_DEMO_MARKET` | marché vivant : un changement de prix toutes les N minutes chez les boutiques fictives (`0` = désactivé) |
| `ENGINE_PORT`, `BACKEND_PORT`, `DASHBOARD_PORT` | ports sur la machine (facultatif) |

Le modèle commenté est dans [`.env.example`](.env.example).

## Développement sans Docker

| Composant | Commandes |
|---|---|
| Moteur Python | `cd spylens` · `python -m venv .venv` · `.venv\Scripts\activate` · `pip install -r requirements.txt` · `uvicorn spylens.api:app --port 8000` |
| API | MySQL local sur 3306, puis `cd spylens-backend` · `mvn spring-boot:run` |
| Dashboard | `cd spylens-dashboard` · `npm install` · `npm run dev` |
| Extension | `cd spylens-extension` · `npm install` · `npm run dev` (reconstruit à chaque modification) |

L'API lancée hors Docker lit aussi le fichier `.env` de la racine (`MAIL_PASSWORD`, `JWT_SECRET`…).
Sans variable `DB_URL`, elle utilise le MySQL local (`localhost:3306`, base `spylens`).

Pour charger la démonstration dans ce MySQL local, lancer d'abord l'API une fois (elle crée les
tables), puis depuis la racine du projet :
`mysql -u root -p --default-character-set=utf8mb4 spylens -e "source demo/donnees-demo.sql"`.

## Tests et pipeline CI/CD

### Lancer les tests en local

| Composant | Commande | Tests |
|---|---|---|
| API (JUnit, base H2 en mémoire) | `cd spylens-backend` · `mvn test` | 198 |
| Moteur Python (pytest) | `cd spylens` · `python -m pytest` | 79 |
| Dashboard (Vitest) | `cd spylens-dashboard` · `npm test` | 54 |
| Extension Chrome (vérification TypeScript) | `cd spylens-extension` · `npx tsc --noEmit -p .` | — |

`mvn test` produit aussi le rapport de couverture JaCoCo : `spylens-backend/target/site/jacoco/index.html`.

### Pipeline CI/CD (GitHub Actions)

```
Envoi du code ─▶ 6 vérifications ─▶ Publier les images ─▶ Tester les images ─▶ Publier la version
                 (CI, en parallèle)  Docker (main)          publiées             (tag v1.2.3)
```

Tout est décrit dans [`.github/workflows/ci.yml`](.github/workflows/ci.yml). Si une étape échoue, les
suivantes ne démarrent pas : une version cassée n'est jamais livrée.

#### Intégration continue (CI)

Elle s'exécute à chaque push, sur toutes les branches, et à chaque pull request vers `main`. Ses 6 jobs
tournent en parallèle :

| Job | Ce qu'il vérifie |
|---|---|
| Moteur Python (pytest) | Tests de l'extraction et du Machine Learning, sous Python 3.12 ; jeu de démonstration à jour avec son générateur |
| API Spring Boot (JUnit + JaCoCo) | Tests JUnit sur H2 ; nombre de tests et couverture affichés dans le résumé |
| Dashboard (Vitest + build) | Tests Vitest, vérification TypeScript et build de production |
| Extension Chrome (tsc + build) | Vérification TypeScript et build de l'extension |
| Plateforme Docker (build + démarrage) | Build des 3 images, démarrage complet, puis test de fumée : santé du moteur, Swagger, inscription et connexion (MySQL), page du dashboard ; chargement de la démonstration (deux fois, sans doublon) et vérification de son contenu |
| Infrastructure Terraform (fmt + validate + plan) | Mise en forme et validité des fichiers de [`infra/`](infra/README.md), puis affichage du plan, sans rien créer |

Si un seul job échoue, le commit apparaît en rouge (❌) sur GitHub et le badge en haut de cette page
passe à « failing ». Le détail se lit dans l'onglet **Actions** du dépôt : job en échec, puis étape
en échec.

Chaque exécution publie des fichiers à télécharger en bas de sa page (conservés 14 jours) :

- `couverture-jacoco` : rapport HTML de couverture de l'API ;
- `extension-chrome` : extension prête à charger dans Chrome (« Charger l'extension non empaquetée ») ;
- `rapports-surefire` : rapports détaillés des tests Java, seulement en cas d'échec.

#### Livraison continue (CD)

Elle démarre seulement si les 6 vérifications réussissent :

| Job | Quand | Ce qu'il fait |
|---|---|---|
| Publier les images Docker | push sur `main` ou version | Envoie les images du moteur, de l'API et du tableau de bord sur `ghcr.io`, le registre de GitHub |
| Tester les images publiées | ensuite | Télécharge ces images, démarre SpyLens avec [`docker-compose.prod.yml`](docker-compose.prod.yml), refait le test de fumée et charge la démonstration ; les images reçoivent alors l'étiquette `latest` ou le numéro de la version |
| Publier sur Docker Hub | ensuite | Copie les images testées sur Docker Hub, avec l'étiquette `latest` (ou le numéro de la version) et le numéro du commit |
| Publier la version | tag `v1.2.3` | Crée la page [Releases](https://github.com/BasmaAlami-ing/spylens/releases) avec l'extension Chrome en zip, le fichier Docker et le modèle de configuration |

Aucun mot de passe n'est écrit dans le dépôt : GitHub fournit un jeton temporaire à chaque exécution,
celui de Docker Hub est un secret du dépôt, et les images sont construites sans le fichier `.env`.

**Images sur Docker Hub** : elles sont publiques, aucun compte n'est nécessaire pour les télécharger.

| Image | Contenu |
|---|---|
| [`alamibasma/spylens-engine`](https://hub.docker.com/r/alamibasma/spylens-engine) | Moteur Python : extraction et Machine Learning |
| [`alamibasma/spylens-backend`](https://hub.docker.com/r/alamibasma/spylens-backend) | API Spring Boot |
| [`alamibasma/spylens-dashboard`](https://hub.docker.com/r/alamibasma/spylens-dashboard) | Tableau de bord |

```powershell
docker pull alamibasma/spylens-dashboard:latest
```

Pour publier sur un autre compte, aller dans **Settings > Secrets and variables > Actions** du dépôt
GitHub : la variable `DOCKERHUB_USERNAME` contient l'identifiant Docker Hub et le secret
`DOCKERHUB_TOKEN` un jeton d'accès « Read & Write ». Sans la variable, cette étape est ignorée.

**Publier une nouvelle version** : mettre son numéro dans `spylens-extension/manifest.json`, envoyer le
commit sur `main`, puis créer le tag :

```powershell
git tag v1.1.0
git push origin v1.1.0
```

SpyLens n'est pas hébergé sur Internet : le pipeline livre une version prête à installer. La mettre en
ligne demanderait un serveur et une adresse HTTPS.

## Problèmes fréquents

- **« port is already allocated »** : un autre programme utilise ce port. Choisir un autre port dans
  `.env` (par exemple `BACKEND_PORT=8081`), puis relancer `docker compose up -d`. Si le port de l'API
  change, reconstruire le dashboard (`--build`) : son adresse d'API est intégrée au build.
- **Les emails ne partent pas** : vérifier `MAIL_PASSWORD` (mot de passe d'application Gmail, pas le
  mot de passe du compte), puis `docker compose logs backend`.
- **Le dashboard affiche « Impossible de joindre l'API »** : vérifier que le service `backend` tourne
  (`docker compose ps`) ; il démarre après la base, soit environ 30 secondes au premier lancement.

## Documentation

- Script de démonstration (soutenance) : [`docs/soutenance/script-demo.md`](docs/soutenance/script-demo.md)
- Détection des prix anormaux : [`docs/ml/US23-detection-anomalies.md`](docs/ml/US23-detection-anomalies.md)
- Prévision du prix (ARIMA) : [`docs/ml/US24-prevision-prix.md`](docs/ml/US24-prevision-prix.md)
- Probabilité de baisse (XGBoost) : [`docs/ml/US25-probabilite-baisse.md`](docs/ml/US25-probabilite-baisse.md)
- Moteur d'extraction : [`spylens/README.md`](spylens/README.md)
- Dashboard : [`spylens-dashboard/README.md`](spylens-dashboard/README.md)
- Extension Chrome : [`spylens-extension/README.md`](spylens-extension/README.md)
