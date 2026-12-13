# SpyLens : veille concurrentielle e-commerce

[![CI](https://github.com/BasmaAlami-ing/spylens/actions/workflows/ci.yml/badge.svg)](https://github.com/BasmaAlami-ing/spylens/actions/workflows/ci.yml)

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

### Commandes utiles

| Action | Commande |
|---|---|
| État des services | `docker compose ps` |
| Journaux de l'API | `docker compose logs -f backend` |
| Arrêter (données conservées) | `docker compose down` |
| Reconstruire après une modification | `docker compose up -d --build` |
| Tout effacer, base comprise | `docker compose down -v` |

### Installer l'extension Chrome

```powershell
cd spylens-extension
npm install
npm run build
```

Puis dans Chrome : `chrome://extensions` → activer le **Mode développeur** → **Charger l'extension non
empaquetée** → choisir le dossier `spylens-extension/dist`. L'extension appelle l'API sur
`http://localhost:8080`.

## Configuration (`.env`)

| Variable | Rôle |
|---|---|
| `MYSQL_ROOT_PASSWORD`, `MYSQL_USER`, `MYSQL_PASSWORD` | comptes de la base MySQL du conteneur |
| `JWT_SECRET` | clé de signature des tokens de connexion (32 caractères minimum) |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | compte Gmail qui envoie les alertes (vide = pas d'envoi) |
| `SCHEDULER_INTERVAL_MS` | fréquence de relecture des produits suivis (3600000 = 1 h) |
| `DB_PORT`, `ENGINE_PORT`, `BACKEND_PORT`, `DASHBOARD_PORT` | ports sur la machine (facultatif) |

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

## Tests et intégration continue

### Lancer les tests en local

| Composant | Commande |
|---|---|
| API (JUnit, base H2 en mémoire) | `cd spylens-backend` · `mvn test` |
| Moteur Python (pytest) | `cd spylens` · `python -m pytest` |
| Dashboard (Vitest) | `cd spylens-dashboard` · `npm test` |
| Extension Chrome (vérification TypeScript) | `cd spylens-extension` · `npx tsc --noEmit -p .` |

`mvn test` produit aussi le rapport de couverture JaCoCo : `spylens-backend/target/site/jacoco/index.html`.

### Intégration continue (GitHub Actions)

Le workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml) s'exécute à chaque push, sur
toutes les branches, et à chaque pull request vers `main`. Ses 5 jobs tournent en parallèle :

| Job | Ce qu'il vérifie |
|---|---|
| Moteur Python (pytest) | Tests de l'extraction et du Machine Learning, sous Python 3.12 |
| API Spring Boot (JUnit + JaCoCo) | Tests JUnit sur H2 ; nombre de tests et couverture affichés dans le résumé |
| Dashboard (Vitest + build) | Tests Vitest, vérification TypeScript et build de production |
| Extension Chrome (tsc + build) | Vérification TypeScript et build de l'extension |
| Plateforme Docker (build + démarrage) | Build des 4 images, démarrage complet, puis test de fumée : santé du moteur, Swagger, inscription et connexion (MySQL), page du dashboard |

Si un seul job échoue, le commit apparaît en rouge (❌) sur GitHub et le badge en haut de cette page
passe à « failing ». Le détail se lit dans l'onglet **Actions** du dépôt : job en échec, puis étape
en échec.

Chaque exécution publie des fichiers à télécharger en bas de sa page (conservés 14 jours) :

- `couverture-jacoco` : rapport HTML de couverture de l'API ;
- `extension-chrome` : extension prête à charger dans Chrome (« Charger l'extension non empaquetée ») ;
- `rapports-surefire` : rapports détaillés des tests Java, seulement en cas d'échec.

## Problèmes fréquents

- **« port is already allocated »** : un autre programme utilise ce port. Choisir un autre port dans
  `.env` (par exemple `BACKEND_PORT=8081`), puis relancer `docker compose up -d`. Si le port de l'API
  change, reconstruire le dashboard (`--build`) : son adresse d'API est intégrée au build.
- **Les emails ne partent pas** : vérifier `MAIL_PASSWORD` (mot de passe d'application Gmail, pas le
  mot de passe du compte), puis `docker compose logs backend`.
- **Le dashboard affiche « Impossible de joindre l'API »** : vérifier que le service `backend` tourne
  (`docker compose ps`) ; il démarre après la base, soit environ 30 secondes au premier lancement.

## Documentation

- Détection des prix anormaux : [`docs/ml/US23-detection-anomalies.md`](docs/ml/US23-detection-anomalies.md)
- Prévision du prix (ARIMA) : [`docs/ml/US24-prevision-prix.md`](docs/ml/US24-prevision-prix.md)
- Probabilité de baisse (XGBoost) : [`docs/ml/US25-probabilite-baisse.md`](docs/ml/US25-probabilite-baisse.md)
- Moteur d'extraction : [`spylens/README.md`](spylens/README.md)
- Dashboard : [`spylens-dashboard/README.md`](spylens-dashboard/README.md)
