# SpyLens — charge le jeu de données de démonstration dans la plateforme Docker (US33)
#
# Depuis la racine du projet, la plateforme étant démarrée (docker compose up -d) :
#   powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1
#       → compte de démonstration demo@spylens.test / spylens-demo (créé s'il n'existe pas)
#   powershell -ExecutionPolicy Bypass -File demo\charger-demo.ps1 -Email votre.adresse@gmail.com
#       → dans VOTRE compte, qui doit déjà exister (votre mot de passe ne change pas)
#
# Relançable à volonté : seules les données de démonstration sont remplacées ; le compte,
# son mot de passe et ses vrais produits suivis restent.

param([string]$Email = "")

Set-Location (Split-Path -Parent $PSScriptRoot)

function Stop-Demo([string]$message) {
    Write-Host $message -ForegroundColor Red
    exit 1
}

# Écrit un fichier UTF-8 sans BOM et le copie dans le conteneur de la base
function Copy-ToDb([string]$contenu, [string]$nom) {
    $local = Join-Path $env:TEMP $nom
    [System.IO.File]::WriteAllText($local, $contenu, (New-Object System.Text.UTF8Encoding $false))
    docker compose cp $local "db:/tmp/$nom" | Out-Null
    $code = $LASTEXITCODE
    Remove-Item $local -ErrorAction SilentlyContinue
    if ($code -ne 0) { Stop-Demo "Impossible de copier $nom dans le conteneur de la base." }
}

$Email = $Email.Trim()
if ($Email -ne "" -and $Email -notmatch '^[^@\s''"\\]+@[^@\s''"\\]+\.[^@\s''"\\]+$') {
    Stop-Demo "Adresse email invalide : $Email"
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

# Compte choisi : il doit exister (inscription dans le tableau de bord ou l'extension)
if ($Email -ne "") {
    Copy-ToDb "SELECT COUNT(*) FROM users WHERE email = '$Email';" "spylens-compte.sql"
    $nb = docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -N -uroot spylens < /tmp/spylens-compte.sql; rm -f /tmp/spylens-compte.sql'
    if ("$nb".Trim() -ne "1") {
        Stop-Demo "Aucun compte $Email. Créez-le d'abord (« Créer un compte » dans le tableau de bord ou l'extension), puis relancez."
    }
}

Write-Host "Chargement des données de démonstration..."
$entete = if ($Email -ne "") { "SET @demo_email = '$Email';" } else { "SET @demo_email = NULL;" }
$sql = [System.IO.File]::ReadAllText((Join-Path (Get-Location) "demo\donnees-demo.sql"), [System.Text.Encoding]::UTF8)
Copy-ToDb ($entete + "`n" + $sql) "donnees-demo.sql"
docker compose exec -T db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql --default-character-set=utf8mb4 -uroot spylens < /tmp/donnees-demo.sql; code=$?; rm -f /tmp/donnees-demo.sql; exit $code'
if ($LASTEXITCODE -ne 0) { Stop-Demo "Le chargement a échoué (voir le message ci-dessus)." }

$compte = if ($Email -ne "") { "$Email (votre mot de passe)" } else { "demo@spylens.test / spylens-demo" }
Write-Host ""
Write-Host "Démonstration chargée." -ForegroundColor Green
Write-Host "  Dashboard           : http://localhost:5173"
Write-Host "  Compte              : $compte"
Write-Host "  Boutiques fictives  : http://localhost:5173/demo/index.html  (pour l'extension Chrome)"
