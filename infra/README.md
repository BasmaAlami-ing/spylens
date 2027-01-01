# Infrastructure de SpyLens avec Terraform

Ce dossier décrit l'infrastructure de SpyLens dans des fichiers. Terraform la crée, la modifie ou la
supprime sur Docker avec une seule commande.

```
Navigateur ─▶ dashboard (nginx) ·············· port 5273
     ├──────▶ backend (Spring Boot) ·········· port 8180 ──▶ engine (moteur Python)
     │              │
     │              ▼
     │            db (MySQL 8) ──▶ volume dev-spylens-db-data
     │              ▲
     └──────▶ adminer ························ port 8280

Les 5 conteneurs sont sur le réseau dev-spylens-net.
```

Docker Compose (à la racine du projet) reste la façon habituelle de lancer SpyLens. Terraform crée une
autre plateforme, avec ses propres noms, ses propres ports et sa propre base, vide au départ : les deux
peuvent tourner en même temps. L'extension Chrome utilise la plateforme Docker Compose.

## Fichiers

| Fichier | Rôle |
|---|---|
| `versions.tf` | Version de Terraform et du provider Docker |
| `variables.tf` | Paramètres : environnement, ports, version, secrets |
| `main.tf` | Réseau, 3 images et 3 conteneurs (moteur, API, tableau de bord) |
| `outputs.tf` | Adresses affichées à la fin |
| `terraform.tfvars` | Valeurs non secrètes |
| `modules/base_donnees/` | Module : MySQL, son volume et Adminer |
| `.terraform.lock.hcl` | Version exacte du provider, à garder dans Git |

Le state (`terraform.tfstate`) contient les mots de passe en clair : il reste sur le PC, jamais dans Git.

## Installer

Docker Desktop doit être démarré. Installer Terraform, puis rouvrir le terminal :

```powershell
winget install Hashicorp.Terraform
```

## Créer la plateforme

Depuis la racine du projet :

```powershell
cd infra
```

Donner les deux secrets (à refaire dans chaque nouveau terminal, **toujours avec les mêmes valeurs**) :

```powershell
$env:TF_VAR_db_password = 'Un-Mot-De-Passe-Solide'
```

```powershell
$env:TF_VAR_jwt_secret = 'une-phrase-secrete-de-plus-de-32-caracteres'
```

Préparer, vérifier, puis créer (répondre `yes`) :

```powershell
terraform init
```

```powershell
terraform plan
```

```powershell
terraform apply
```

Le premier `apply` dure plusieurs minutes, le temps de construire les trois images. Il se termine quand
l'API répond. `terraform output` réaffiche les adresses.

| Environnement | Tableau de bord | API (Swagger) | Adminer |
|---|---|---|---|
| dev | http://localhost:5273 | http://localhost:8180/swagger-ui.html | http://localhost:8280 |
| recette | http://localhost:5274 | http://localhost:8181/swagger-ui.html | http://localhost:8281 |
| prod | http://localhost:5275 | http://localhost:8182/swagger-ui.html | http://localhost:8282 |

Connexion à Adminer : système **MySQL / MariaDB**, serveur `db`, utilisateur `spylens`, mot de passe
`TF_VAR_db_password`, base `spylens`.

### Charger la démonstration

Compte `demo@spylens.test`, mot de passe `spylens-demo` :

```powershell
docker cp ../demo/donnees-demo.sql dev-spylens-db:/tmp/demo.sql
```

```powershell
docker exec dev-spylens-db sh -c 'sed s/localhost:5173/localhost:5273/g /tmp/demo.sql | MYSQL_PWD=$MYSQL_PASSWORD mysql --default-character-set=utf8mb4 -u spylens spylens'
```

La commande remplace le port 5173 de Docker Compose par celui de dev (5273), pour que les images des produits
s'affichent.

## Démonstration en 5 étapes

1. **Rien à faire.** Relancer `terraform plan` : « No changes ». La réalité correspond au code.
2. **Panne (drift).** Supprimer un conteneur à la main, puis lancer `terraform plan` : Terraform propose de
   recréer seulement celui-là. `terraform apply` répare.

   ```powershell
   docker rm -f dev-spylens-adminer
   ```

3. **Modification.** Changer le port d'Adminer : le plan affiche `-/+`, le conteneur est remplacé et la
   base n'est pas touchée.

   ```powershell
   terraform plan -var 'ports_adminer={dev=8290,recette=8281,prod=8282}'
   ```

4. **State.** `terraform state list` montre tout ce que Terraform gère.
5. **Deuxième environnement.** Le même code crée une recette séparée, avec son propre state :

   ```powershell
   terraform workspace new recette
   ```

   ```powershell
   terraform apply
   ```

Le code d'une application change ? `terraform apply` reconstruit son image : `main.tf` calcule une
empreinte des fichiers sources de chaque image.

## Supprimer

`destroy` efface les conteneurs, le réseau **et la base** de l'environnement choisi. Docker Compose n'est
pas concerné.

```powershell
terraform workspace select recette
```

```powershell
terraform destroy
```

```powershell
terraform workspace select default
```

```powershell
terraform workspace delete recette
```

```powershell
terraform destroy
```

## Problèmes fréquents

- **« Cannot connect to the Docker daemon »** : démarrer Docker Desktop. Si l'erreur reste, décommenter la
  ligne `host` dans `versions.tf`.
- **« port is already allocated »** : un autre programme utilise ce port. Changer le port dans
  `variables.tf`, puis relancer `terraform apply`.
- **L'API ne démarre plus après un changement de mot de passe** : MySQL garde le mot de passe choisi à la
  création du volume. Remettre l'ancien, ou tout recréer avec `terraform destroy` puis `terraform apply`.
- **« context deadline exceeded » pendant `terraform init`** : Internet est lent. Relancer la commande.
