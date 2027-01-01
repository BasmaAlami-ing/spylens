variable "environnement" {
  description = "Nom de l'environnement (dev, recette, prod)"
  type        = string
  default     = "dev"

  validation {
    condition     = contains(["dev", "recette", "prod"], var.environnement)
    error_message = "L'environnement doit être dev, recette ou prod."
  }
}

variable "version_app" {
  description = "Étiquette des trois images SpyLens"
  type        = string
  default     = "1.1.0"
}

# ---------- Ports de la machine, un par environnement
# Différents de ceux de Docker Compose (5173 et 8080) : les deux peuvent tourner ensemble

variable "ports_dashboard" {
  description = "Port du tableau de bord, selon l'environnement"
  type        = map(number)
  default = {
    dev     = 5273
    recette = 5274
    prod    = 5275
  }
}

variable "ports_api" {
  description = "Port de l'API Spring Boot, selon l'environnement"
  type        = map(number)
  default = {
    dev     = 8180
    recette = 8181
    prod    = 8182
  }
}

variable "ports_adminer" {
  description = "Port d'Adminer, selon l'environnement"
  type        = map(number)
  default = {
    dev     = 8280
    recette = 8281
    prod    = 8282
  }
}

# ---------- Secrets : fournis par TF_VAR_db_password et TF_VAR_jwt_secret, jamais dans un fichier

variable "db_password" {
  description = "Mot de passe MySQL de l'utilisateur spylens"
  type        = string
  sensitive   = true
}

variable "jwt_secret" {
  description = "Clé de signature des jetons de connexion (32 caractères minimum)"
  type        = string
  sensitive   = true

  validation {
    condition     = length(var.jwt_secret) >= 32
    error_message = "La clé JWT doit contenir au moins 32 caractères."
  }
}
