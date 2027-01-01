# Infrastructure de SpyLens : un réseau, une base MySQL avec son volume, Adminer et les 3 applications

locals {
  # Le workspace donne l'environnement, sauf « default » qui garde la variable
  env     = terraform.workspace == "default" ? var.environnement : terraform.workspace
  prefixe = "${local.env}-spylens"

  port_dashboard = var.ports_dashboard[local.env]
  port_api       = var.ports_api[local.env]
  url_dashboard  = "http://localhost:${local.port_dashboard}"
  url_api        = "http://localhost:${local.port_api}"

  # Fichiers qui entrent dans chaque image : si l'un d'eux change, Terraform reconstruit l'image
  racine = "${path.module}/.."
  sources = {
    spylens           = ["Dockerfile", "requirements.txt", "sites.example.yaml", "spylens/**/*.py", "models/**"]
    spylens-backend   = ["Dockerfile", "pom.xml", "src/main/**"]
    spylens-dashboard = ["Dockerfile", "nginx.conf", "index.html", "*.json", "vite.config.ts", "src/**", "public/**"]
  }
  empreintes = {
    for dossier, motifs in local.sources : dossier => sha1(join("", flatten([
      for motif in motifs : [
        for fichier in fileset("${local.racine}/${dossier}", motif) : filesha1("${local.racine}/${dossier}/${fichier}")
      ]
    ])))
  }
}

# ---------- Réseau

resource "docker_network" "reseau" {
  name = "${local.prefixe}-net"
}

# ---------- Base de données et administration (module)

module "base_donnees" {
  source = "./modules/base_donnees"

  prefixe      = local.prefixe
  reseau       = docker_network.reseau.name
  mot_de_passe = var.db_password
  port_adminer = var.ports_adminer[local.env]
}

# ---------- Images construites avec les Dockerfile du projet

resource "docker_image" "moteur" {
  name         = "spylens-engine:${var.version_app}"
  keep_locally = true
  triggers     = { sources = local.empreintes["spylens"] }

  build {
    context = "${local.racine}/spylens"
  }
}

resource "docker_image" "api" {
  name         = "spylens-backend:${var.version_app}"
  keep_locally = true
  triggers     = { sources = local.empreintes["spylens-backend"] }

  build {
    context = "${local.racine}/spylens-backend"
  }
}

# L'adresse de l'API est intégrée au site pendant sa construction : une image par environnement
resource "docker_image" "dashboard" {
  name         = "spylens-dashboard:${var.version_app}-${local.env}"
  keep_locally = true
  triggers     = { sources = local.empreintes["spylens-dashboard"] }

  build {
    context    = "${local.racine}/spylens-dashboard"
    build_args = { VITE_API_URL = local.url_api }
  }
}

# ---------- Moteur Python : extraction et prédictions (joignable seulement par l'API)

resource "docker_container" "moteur" {
  name    = "${local.prefixe}-engine"
  image   = docker_image.moteur.image_id
  restart = "unless-stopped"

  wait         = true # Terraform attend que le moteur réponde avant de lancer l'API
  wait_timeout = 120

  healthcheck {
    test         = ["CMD", "python", "-c", "import urllib.request; urllib.request.urlopen('http://localhost:8000/health', timeout=3)"]
    interval     = "10s"
    timeout      = "5s"
    retries      = 10
    start_period = "15s"
  }

  networks_advanced {
    name    = docker_network.reseau.name
    aliases = ["engine"]
  }
}

# ---------- API Spring Boot

resource "docker_container" "api" {
  name    = "${local.prefixe}-backend"
  image   = docker_image.api.image_id
  restart = "unless-stopped"

  env = [
    "DB_URL=jdbc:mysql://db:3306/spylens?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
    "DB_USERNAME=spylens",
    "DB_PASSWORD=${var.db_password}",
    "JWT_SECRET=${var.jwt_secret}",
    "PYTHON_SERVICE_URL=http://engine:8000",
    "CORS_ALLOWED_ORIGINS=${local.url_dashboard}",
    "DASHBOARD_URL=${local.url_dashboard}",
    "SPYLENS_DEMO=${local.env == "prod" ? "false" : "true"}", # pas de mode démonstration en production
    "TZ=Europe/Paris",
  ]

  ports {
    internal = 8080
    external = local.port_api
  }

  wait         = true
  wait_timeout = 180

  healthcheck {
    test         = ["CMD", "bash", "-c", "</dev/tcp/127.0.0.1/8080"]
    interval     = "5s"
    timeout      = "3s"
    retries      = 30
    start_period = "20s"
  }

  networks_advanced {
    name    = docker_network.reseau.name
    aliases = ["backend"]
  }

  # L'API n'utilise aucun attribut de la base ni du moteur : le lien est déclaré explicitement
  depends_on = [module.base_donnees, docker_container.moteur]
}

# ---------- Tableau de bord React, servi par nginx

resource "docker_container" "dashboard" {
  name    = "${local.prefixe}-dashboard"
  image   = docker_image.dashboard.image_id
  restart = "unless-stopped"

  ports {
    internal = 80
    external = local.port_dashboard
  }

  networks_advanced {
    name = docker_network.reseau.name
  }

  depends_on = [docker_container.api]
}
