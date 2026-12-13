#!/bin/sh
# SpyLens — charge le jeu de données de démonstration dans la plateforme Docker (US33)
#
# Depuis la racine du projet, la plateforme étant démarrée (docker compose up -d) :
#   sh demo/charger-demo.sh
#
# Relançable à volonté : la démonstration précédente est remplacée, les autres données restent.
# Compte de démonstration : demo@spylens.test / spylens-demo

cd "$(dirname "$0")/.." || exit 1

services=$(docker compose ps --status running --services) || {
  echo "Docker ne répond pas : démarrez Docker, puis réessayez." >&2; exit 1; }
if ! echo "$services" | grep -qx db || ! echo "$services" | grep -qx backend; then
  echo "La plateforme n'est pas démarrée : lancez d'abord « docker compose up -d »." >&2
  exit 1
fi

# Les tables sont créées par l'API à son premier démarrage (une trentaine de secondes)
echo "Attente des tables de la base..."
i=0
until docker compose exec -T db sh -c 'echo DESCRIBE alert_notifications | MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot spylens >/dev/null 2>&1'; do
  i=$((i + 1))
  if [ "$i" -ge 60 ]; then
    echo "Les tables n'existent pas encore : vérifiez « docker compose logs backend »." >&2
    exit 1
  fi
  sleep 2
done

echo "Chargement des données de démonstration..."
docker compose cp demo/donnees-demo.sql db:/tmp/donnees-demo.sql || exit 1
docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql --default-character-set=utf8mb4 -uroot spylens < /tmp/donnees-demo.sql; code=$?; rm -f /tmp/donnees-demo.sql; exit $code' || {
  echo "Le chargement a échoué (voir le message ci-dessus)." >&2; exit 1; }

echo
echo "Démonstration chargée."
echo "  Dashboard           : http://localhost:5173"
echo "  Compte              : demo@spylens.test / spylens-demo"
echo "  Boutiques fictives  : http://localhost:5173/demo/index.html  (pour l'extension Chrome)"
