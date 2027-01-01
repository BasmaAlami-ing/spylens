# Un module indique lui aussi d'où vient le provider, sinon Terraform cherche « hashicorp/docker »
terraform {
  required_providers {
    docker = {
      source = "kreuzwerker/docker"
    }
  }
}
