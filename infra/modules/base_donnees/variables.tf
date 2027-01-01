variable "prefixe" {
  description = "Début du nom des ressources, par exemple dev-spylens"
  type        = string
}

variable "reseau" {
  description = "Nom du réseau Docker à rejoindre"
  type        = string
}

variable "mot_de_passe" {
  description = "Mot de passe MySQL de l'utilisateur spylens"
  type        = string
  sensitive   = true
}

variable "port_adminer" {
  description = "Port de la machine pour Adminer"
  type        = number
}
