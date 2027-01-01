output "environnement" {
  value = local.env
}

output "reseau" {
  value = docker_network.reseau.name
}

output "url_dashboard" {
  description = "Tableau de bord SpyLens"
  value       = local.url_dashboard
}

output "url_api" {
  description = "Documentation Swagger de l'API"
  value       = "${local.url_api}/swagger-ui.html"
}

output "url_adminer" {
  description = "Adminer (serveur db, utilisateur spylens, base spylens)"
  value       = module.base_donnees.url_adminer
}

output "conteneur_db" {
  value = module.base_donnees.nom_conteneur_db
}
