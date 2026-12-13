#!/bin/sh
# SpyLens — charge le jeu de données de démonstration dans la plateforme Docker (US33)
#
# Depuis la racine du projet, la plateforme étant démarrée (docker compose up -d) :
#   sh demo/charger-demo.sh
#       → compte de démonstration demo@spylens.test / spylens-demo (créé s'il n'existe pas)
#   sh demo/charger-demo.sh votre.adresse@gmail.com
#       → dans VOTRE compte, qui doit déjà exister (votre mot de passe ne change pas)
#
# Relançable à volonté : seules les données de démonstration sont remplacées ; le compte,
# son mot de passe et ses vrais produits suivis restent.

cd "$(dirname "$0")/.." || exit 1
EMAIL=$(printf '%s' "${1:-}" | tr -d '[:space:]')

if [ -n "$EMAIL" ] && ! printf '%s' "$EMAIL" | grep -Eq "^[^@'\"\\\\]+@[^@'\"\\\\]+\.[^@'\"\\\\]+$"; then
  echo "Adresse email invalide : $EMAIL" >&2
  exit 1
fi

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

tmp=$(mktemp -d) || exit 1
trap 'rm -rf "$tmp"' EXIT

# Compte choisi : il doit exister (inscription dans le tableau de bord ou l'extension)
if [ -n "$EMAIL" ]; then
  printf "SELECT COUNT(*) FROM users WHERE email = '%s';\n" "$EMAIL" > "$tmp/spylens-compte.sql"
  docker compose cp "$tmp/spylens-compte.sql" db:/tmp/spylens-compte.sql > /dev/null || exit 1
  nb=$(docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -N -uroot spylens < /tmp/spylens-compte.sql; rm -f /tmp/spylens-compte.sql' | tr -d '[:space:]')
  if [ "$nb" != "1" ]; then
    echo "Aucun compte $EMAIL. Créez-le d'abord (« Créer un compte » dans le tableau de bord ou l'extension), puis relancez." >&2
    exit 1
  fi
  printf "SET @demo_email = '%s';\n" "$EMAIL" > "$tmp/donnees-demo.sql"
  compte="$EMAIL (votre mot de passe)"
else
  echo "SET @demo_email = NULL;" > "$tmp/donnees-demo.sql"
  compte="demo@spylens.test / spylens-demo"
fi
cat demo/donnees-demo.sql >> "$tmp/donnees-demo.sql"

echo "Chargement des données de démonstration..."
docker compose cp "$tmp/donnees-demo.sql" db:/tmp/donnees-demo.sql > /dev/null || exit 1
docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql --default-character-set=utf8mb4 -uroot spylens < /tmp/donnees-demo.sql; code=$?; rm -f /tmp/donnees-demo.sql; exit $code' || {
  echo "Le chargement a échoué (voir le message ci-dessus)." >&2; exit 1; }

echo
echo "Démonstration chargée."
echo "  Dashboard           : http://localhost:5173"
echo "  Compte              : $compte"
echo "  Boutiques fictives  : http://localhost:5173/demo/index.html  (pour l'extension Chrome)"
