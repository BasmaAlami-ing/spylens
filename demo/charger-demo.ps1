# SpyLens — charge le jeu de données de démonstration dans la plateforme Docker (US33)
#
# Depuis la racine du projet, la plateforme étant démarrée (docker compose up -d) :
#   powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1
#
# Relançable à volonté : la démonstration précédente est remplacée, les autres données restent.
# Compte de démonstration : demo@spylens.test / spylens-demo

Set-Location (Split-Path -Parent $PSScriptRoot)

function Stop-Demo([string]$message) {
    Write-Host $message -ForegroundColor Red
    exit 1
}

$services = docker compose ps --status running --services
if ($LASTEXITCODE -ne 0) { Stop-Demo "Docker ne répond pas : lancez Docker Desktop, puis réessayez." }
if (-not ($services -contains 'db') -or -not ($services -contains 'backend')) {
    Stop-Demo "La plateforme n'est pas démarrée : lancez d'abord « docker compose up -d »."
}

# Les tables sont créées par l'API à son premier démarrage (une trentaine de secondes)
Write-Host "Attente des tables de la base..."
$pret = $false
for ($i = 0; $i -lt 60; $i++) {
    docker compose exec -T db sh -c 'echo DESCRIBE alert_notifications | MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot spylens >/dev/null 2>&1'
    if ($LASTEXITCODE -eq 0) { $pret = $true; break }
    Start-Sleep -Seconds 2
}
if (-not $pret) { Stop-Demo "Les tables n'existent pas encore : vérifiez « docker compose logs backend »." }

Write-Host "Chargement des données de démonstration..."
docker compose cp demo/donnees-demo.sql db:/tmp/donnees-demo.sql
if ($LASTEXITCODE -ne 0) { Stop-Demo "Impossible de copier le fichier SQL dans le conteneur de la base." }
docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql --default-character-set=utf8mb4 -uroot spylens < /tmp/donnees-demo.sql; code=$?; rm -f /tmp/donnees-demo.sql; exit $code'
if ($LASTEXITCODE -ne 0) { Stop-Demo "Le chargement a échoué (voir le message ci-dessus)." }

Write-Host ""
Write-Host "Démonstration chargée." -ForegroundColor Green
Write-Host "  Dashboard           : http://localhost:5173"
Write-Host "  Compte              : demo@spylens.test / spylens-demo"
Write-Host "  Boutiques fictives  : http://localhost:5173/demo/index.html  (pour l'extension Chrome)"
