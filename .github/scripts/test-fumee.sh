#!/bin/sh
# SpyLens — test de fumée du pipeline CI/CD : la plateforme démarrée répond-elle vraiment ?
# Utilisé deux fois : sur les images construites (CI), puis sur les images publiées (CD).
set -e

# L'API démarre après la base et le moteur : on lui laisse jusqu'à 2 minutes
for i in $(seq 1 60); do
  curl -fs -o /dev/null http://localhost:8080/v3/api-docs && break
  sleep 2
done
echo "Moteur Python :"; curl -fsS http://localhost:8000/health; echo
echo "Swagger de l'API :"; curl -fsS -o /dev/null -w "%{http_code}\n" http://localhost:8080/v3/api-docs
echo "Inscription puis connexion (écriture et lecture dans MySQL) :"
body='{"email":"ci@spylens.test","password":"motdepasse-ci"}'
curl -fsS -X POST -H 'Content-Type: application/json' -d "$body" http://localhost:8080/auth/register; echo
curl -fsS -X POST -H 'Content-Type: application/json' -d "$body" http://localhost:8080/auth/login | grep '"token"' > /dev/null
echo "Connexion OK, token JWT reçu"
echo "Connexion depuis l'extension Chrome (en-tête Origin chrome-extension://…) :"
curl -fsS -X POST -H 'Origin: chrome-extension://abcdefghijklmnopabcdefghijklmnop' \
  -H 'Content-Type: application/json' -d "$body" http://localhost:8080/auth/login | grep '"token"' > /dev/null
echo "Extension OK"
echo "Dashboard :"; curl -fsS http://localhost:5173 | grep '<title>SpyLens' > /dev/null
echo "Dashboard OK"
