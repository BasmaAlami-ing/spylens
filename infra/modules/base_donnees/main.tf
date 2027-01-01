# Base MySQL avec son volume, et Adminer pour la consulter dans le navigateur

resource "docker_volume" "donnees" {
  name = "${var.prefixe}-db-data"
}

resource "docker_image" "mysql" {
  name         = "mysql:8.0"
  keep_locally = true
}

resource "docker_image" "adminer" {
  name         = "adminer:5"
  keep_locally = true
}

resource "docker_container" "db" {
  name    = "${var.prefixe}-db"
  image   = docker_image.mysql.image_id
  restart = "unless-stopped"

  env = [
    "MYSQL_DATABASE=spylens",
    "MYSQL_USER=spylens",
    "MYSQL_PASSWORD=${var.mot_de_passe}",
    "MYSQL_RANDOM_ROOT_PASSWORD=yes", # le compte root n'est pas utilisé
    "TZ=Europe/Paris",
  ]

  volumes {
    volume_name    = docker_volume.donnees.name
    container_path = "/var/lib/mysql"
  }

  wait         = true # Terraform attend que MySQL soit prêt avant de lancer l'API
  wait_timeout = 180

  healthcheck {
    test         = ["CMD-SHELL", "MYSQL_PWD=$MYSQL_PASSWORD mysqladmin ping -h 127.0.0.1 -u spylens --silent"]
    interval     = "5s"
    timeout      = "5s"
    retries      = 30
    start_period = "20s"
  }

  networks_advanced {
    name    = var.reseau
    aliases = ["db"]
  }
}

resource "docker_container" "adminer" {
  name    = "${var.prefixe}-adminer"
  image   = docker_image.adminer.image_id
  restart = "unless-stopped"

  env = ["ADMINER_DEFAULT_SERVER=db"]

  ports {
    internal = 8080
    external = var.port_adminer
    ip       = "127.0.0.1" # accessible seulement depuis cette machine
  }

  networks_advanced {
    name = var.reseau
  }

  depends_on = [docker_container.db]
}
