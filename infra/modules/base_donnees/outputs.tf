output "url_adminer" {
  value = "http://localhost:${var.port_adminer}"
}

output "nom_conteneur_db" {
  value = docker_container.db.name
}
