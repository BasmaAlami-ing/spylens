"""SpyLens — générateur du jeu de données de démonstration (US33).

Produit deux choses, toujours identiques d'une exécution à l'autre :
  - demo/donnees-demo.sql : le script SQL chargé par demo/charger-demo.ps1 (ou .sh) ;
  - spylens-dashboard/public/demo/ : une page produit par article des boutiques fictives,
    servie par le dashboard (http://localhost:5173/demo/index.html) pour montrer l'extension
    Chrome sans internet.

Les dates sont relatives au moment du chargement (UTC_TIMESTAMP() - n minutes) : l'historique
se termine toujours « aujourd'hui », même si la démo est chargée des semaines plus tard.

Les événements (baisses, hausses, ruptures, prix anormaux) et l'historique des alertes sont
déduits des relevés de prix avec les mêmes règles que le backend (ChangeDetector,
PriceAnomalyDetector, AlertDispatcher) : les données sont celles que l'application aurait
produites elle-même.

Usage (depuis la racine du dépôt) :  python demo/generer_demo.py
"""

from __future__ import annotations

import html
import json
from dataclasses import dataclass, field
from decimal import ROUND_HALF_UP, Decimal
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
SQL_SORTIE = RACINE / "demo" / "donnees-demo.sql"
PAGES_SORTIE = RACINE / "spylens-dashboard" / "public" / "demo"
URL_PAGES = "http://localhost:5173/demo"

DEMO_EMAIL = "demo@spylens.test"
DEMO_MOT_DE_PASSE = "spylens-demo"
# BCrypt (coût 10) de « spylens-demo », comme BCryptPasswordEncoder du backend
DEMO_HASH = "$2a$10$9Qf1sLNBvHfNSfM4U/Ls4ORSezPXmmL2BOt04t.jZzWspXN1GhAkC"


# ── Boutiques fictives (domaines réservés .example : jamais de vrai site derrière) ──
@dataclass(frozen=True)
class Boutique:
    cle: str
    domaine: str
    nom: str
    plateforme: str  # SHOPIFY | GENERIC


BOUTIQUES = [
    Boutique("techmarket", "techmarket.example", "TechMarket", "GENERIC"),
    Boutique("electroplus", "electroplus.example", "ElectroPlus", "SHOPIFY"),
    Boutique("numeriko", "numeriko.example", "Numériko", "GENERIC"),
]
PAR_CLE = {b.cle: b for b in BOUTIQUES}


@dataclass
class Produit:
    cle: str
    boutique: str
    titre: str
    slug: str
    categorie: str
    # Relevés : (jours avant aujourd'hui, prix, en stock). Comme le planificateur du backend,
    # on n'enregistre un relevé que lorsque le prix ou le stock change.
    releves: list[tuple[int, float, bool]]
    index: int = 0
    evenements: list[dict] = field(default_factory=list)

    @property
    def url(self) -> str:
        return f"{URL_PAGES}/{self.boutique}/{self.slug}.html"

    @property
    def var(self) -> str:
        return "@p_" + self.cle.replace("-", "_")


def r(*points) -> list[tuple[int, float, bool]]:
    """Raccourci : (jours, prix) ou (jours, prix, en_stock)."""
    return [(p[0], p[1], p[2] if len(p) > 2 else True) for p in points]


PRODUITS = [
    # ── Casque Sony : vendu dans les 3 boutiques (comparaison), promo inhabituelle chez TechMarket
    Produit("tm-sony", "techmarket", "Casque Sony WH-1000XM5 Noir", "casque-sony-wh-1000xm5", "Audio",
            r((89, 379.99), (71, 369.99), (58, 359.99), (44, 349.99), (31, 339.99),
              (21, 299.99), (17, 339.99), (9, 329.99), (3, 319.99))),
    Produit("ep-sony", "electroplus", "Sony WH-1000XM5 Casque sans fil Noir",
            "sony-wh-1000xm5-noir", "Audio",
            r((88, 389.00), (66, 379.00), (50, 369.00), (35, 359.00), (20, 329.00), (14, 349.00), (6, 344.00))),
    Produit("nk-sony", "numeriko", "Casque sans fil Sony WH-1000XM5 - noir", "casque-sans-fil-sony-wh-1000xm5",
            "Audio",
            r((85, 374.90), (60, 354.90), (40, 339.90), (24, 309.90), (16, 329.90), (4, 309.90))),
    # ── iPhone 15 : le 256 Go ne doit PAS être apparié au 128 Go (stockage différent)
    Produit("tm-iphone", "techmarket", "Apple iPhone 15 128 Go Noir", "apple-iphone-15-128-go-noir",
            "Smartphones",
            r((89, 969.00), (62, 929.00), (38, 899.00), (12, 879.00))),
    Produit("ep-iphone", "electroplus", "iPhone 15 128 Go - Noir - Apple", "iphone-15-128-go-noir",
            "Smartphones",
            r((87, 959.00), (70, 949.00), (45, 909.00), (25, 889.00), (6, 869.00))),
    Produit("nk-iphone256", "numeriko", "Apple iPhone 15 256 Go Noir", "apple-iphone-15-256-go-noir",
            "Smartphones",
            r((86, 1099.00), (55, 1069.00), (30, 1029.00), (10, 999.00))),
    # ── Tablette Samsung : baisse régulière (tendance visible dans la prévision ARIMA)
    Produit("tm-tab", "techmarket", "Samsung Galaxy Tab S9 FE 128 Go Wi-Fi Gris",
            "samsung-galaxy-tab-s9-fe-128-go", "Tablettes",
            r((89, 449.00), (65, 429.00), (47, 399.00), (29, 389.00), (13, 379.00), (2, 369.00))),
    Produit("ep-tab", "electroplus", "Tablette Samsung Galaxy Tab S9 FE Wi-Fi 128 Go Gris",
            "tablette-samsung-galaxy-tab-s9-fe", "Tablettes",
            r((84, 439.00), (52, 409.00), (33, 399.00), (18, 389.00), (8, 384.00))),
    # ── Switch OLED : rupture puis retour en stock chez TechMarket, hausse chez Numériko
    Produit("tm-switch", "techmarket", "Console Nintendo Switch OLED Blanche", "console-nintendo-switch-oled",
            "Consoles",
            r((89, 349.99), (46, 339.99), (12, 339.99, False), (5, 329.99))),
    Produit("ep-switch", "electroplus", "Nintendo Switch modèle OLED - Blanche", "nintendo-switch-oled-blanche",
            "Consoles",
            r((83, 344.99), (39, 334.99), (15, 329.99))),
    Produit("nk-switch", "numeriko", "Console Nintendo Switch OLED (blanche)", "console-switch-oled-blanche",
            "Consoles",
            r((80, 339.90), (26, 329.90), (2, 344.90))),
    # ── Dyson V15 : erreur de prix (64,90 € au lieu de 649 €) chez TechMarket → prix anormal
    Produit("tm-dyson", "techmarket", "Aspirateur balai Dyson V15 Detect Absolute", "dyson-v15-detect-absolute",
            "Électroménager",
            r((89, 699.00), (76, 689.00), (63, 679.00), (52, 669.00), (40, 659.00), (27, 649.00),
              (4, 64.90), (3, 649.00), (1, 629.00))),
    Produit("ep-dyson", "electroplus", "Dyson V15 Detect Absolute - Aspirateur balai sans fil", "dyson-v15-detect",
            "Électroménager",
            r((82, 689.00), (58, 669.00), (36, 649.00), (19, 639.00), (5, 619.00))),
    # ── Souris Logitech : petites baisses successives
    Produit("tm-mx", "techmarket", "Souris Logitech MX Master 3S Graphite", "souris-logitech-mx-master-3s",
            "Accessoires",
            r((89, 109.99), (54, 99.99), (23, 94.99), (6, 89.99))),
    Produit("nk-mx", "numeriko", "Logitech MX Master 3S souris sans fil - Graphite", "logitech-mx-master-3s",
            "Accessoires",
            r((81, 114.90), (48, 104.90), (20, 99.90), (3, 92.90))),
]
PRODUIT = {p.cle: p for p in PRODUITS}


@dataclass(frozen=True)
class AlerteDemo:
    produit: str
    type: str
    seuil: float | None  # PRICE_DROP : baisse minimale en %
    creee_il_y_a: int  # jours
    active: bool = True


ALERTES = [
    AlerteDemo("tm-sony", "PRICE_DROP", 5.0, 80),
    AlerteDemo("tm-sony", "PRICE_ANOMALY", None, 80),
    AlerteDemo("ep-iphone", "PRICE_DROP", None, 75),
    AlerteDemo("tm-mx", "PRICE_DROP", 5.0, 60),
    AlerteDemo("tm-dyson", "PRICE_ANOMALY", None, 60),
    AlerteDemo("nk-switch", "PRICE_RISE", None, 40),
    AlerteDemo("tm-switch", "OUT_OF_STOCK", None, 30),
    AlerteDemo("tm-switch", "BACK_IN_STOCK", None, 30),
    AlerteDemo("tm-tab", "PRICE_DROP", 10.0, 50, active=False),  # désactivée (US19)
]


# ── Mêmes règles que le backend ───────────────────────────────────────────────
def mediane(valeurs: list[float]) -> float:
    v = sorted(valeurs)
    n = len(v)
    return v[n // 2] if n % 2 else (v[n // 2 - 1] + v[n // 2]) / 2


def prix_anormal(historique: list[float], prix: float) -> float | None:
    """PriceAnomalyDetector.evaluate (réglages par défaut). Renvoie la médiane si anormal."""
    recent = historique[-30:]
    if len(recent) < 5:
        return None
    med = mediane(recent)
    mad = mediane([abs(p - med) for p in recent])
    ecart = 0 if med == 0 else (prix - med) / med
    if mad == 0:
        loin = abs(ecart) >= 0.30
    else:
        loin = abs(0.6745 * (prix - med) / mad) >= 3.5
    if not loin or abs(ecart) < 0.10:
        return None
    deja_vu = sum(1 for p in recent if abs(p - prix) <= 0.02 * prix)
    return None if deja_vu >= 2 else med


def minutes(produit: Produit, jours: int) -> int:
    """Moment du relevé : `jours` jours avant le chargement, à une heure qui varie un peu."""
    return jours * 1440 + (produit.index * 37 + jours * 13) % 360


def deduire_evenements(produit: Produit) -> None:
    """ChangeDetector.detect appliqué à chaque relevé."""
    precedent = None
    historique: list[float] = []
    for jours, prix, en_stock in produit.releves:
        m = minutes(produit, jours)
        if precedent is not None:
            ancien_prix, ancien_stock = precedent
            if prix < ancien_prix:
                produit.evenements.append(dict(type="PRICE_DROP", ancien=ancien_prix, nouveau=prix, m=m, prix=prix))
            elif prix > ancien_prix:
                produit.evenements.append(dict(type="PRICE_RISE", ancien=ancien_prix, nouveau=prix, m=m, prix=prix))
            med = prix_anormal(historique, prix)
            if med is not None:
                produit.evenements.append(dict(type="PRICE_ANOMALY", ancien=round(med, 2), nouveau=prix, m=m, prix=prix))
            if en_stock != ancien_stock:
                produit.evenements.append(dict(type="BACK_IN_STOCK" if en_stock else "OUT_OF_STOCK",
                                               ancien=None, nouveau=None, m=m, prix=prix))
        else:
            produit.evenements.append(dict(type="NEW_PRODUCT", ancien=None, nouveau=prix, m=m, prix=prix))
        historique.append(prix)
        precedent = (prix, en_stock)


def alerte_declenchee(alerte: AlerteDemo, ev: dict) -> bool:
    """AlertDispatcher.matches : même type ; pour PRICE_DROP, baisse (arrondie à 0,01 %) ≥ seuil."""
    if alerte.type != ev["type"]:
        return False
    if ev["type"] == "PRICE_DROP" and alerte.seuil is not None:
        ancien, nouveau = Decimal(str(ev["ancien"])), Decimal(str(ev["nouveau"]))
        pct = ((ancien - nouveau) * 100 / ancien).quantize(Decimal("0.01"), ROUND_HALF_UP)
        return pct >= Decimal(str(alerte.seuil))
    return True


# ── SQL ──────────────────────────────────────────────────────────────────────
def q(texte: str | None) -> str:
    if texte is None:
        return "NULL"
    return "'" + texte.replace("\\", "\\\\").replace("'", "''") + "'"


def num(valeur: float | None) -> str:
    return "NULL" if valeur is None else f"{valeur:.2f}"


def il_y_a(m: int) -> str:
    return f"UTC_TIMESTAMP() - INTERVAL {m} MINUTE"


def generer_sql() -> str:
    domaines = ", ".join(q(b.domaine) for b in BOUTIQUES)
    l: list[str] = []
    w = l.append
    w("-- SpyLens — jeu de données de démonstration (US33)")
    w("-- FICHIER GÉNÉRÉ par demo/generer_demo.py : ne pas modifier à la main.")
    w("-- Chargement : demo/charger-demo.ps1 (Windows) ou demo/charger-demo.sh (Linux, macOS).")
    w("-- Relançable : les données de démonstration précédentes sont d'abord supprimées.")
    w(f"-- Compte : {DEMO_EMAIL} / {DEMO_MOT_DE_PASSE}")
    w("")
    w("SET NAMES utf8mb4;")
    w("START TRANSACTION;")
    w("")
    w("-- ── 1. Supprimer la démonstration précédente ──────────────────────────────")
    w(f"SET @demo_user := (SELECT id FROM users WHERE email = {q(DEMO_EMAIL)});")
    w("DROP TEMPORARY TABLE IF EXISTS demo_products;")
    w("CREATE TEMPORARY TABLE demo_products AS")
    w("  SELECT p.id FROM products p JOIN stores s ON s.id = p.store_id")
    w(f"  WHERE s.domain IN ({domaines}) OR p.url LIKE {q(URL_PAGES + '/%')};")
    w("DELETE FROM alert_notifications WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM alert_notifications WHERE user_id = @demo_user;")
    w("DELETE FROM alerts WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM alerts WHERE user_id = @demo_user;")
    w("DELETE FROM product_matches WHERE product_a_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM product_matches WHERE product_b_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM product_matches WHERE user_id = @demo_user;")
    w("DELETE FROM watchlists WHERE product_id IN (SELECT id FROM demo_products);")
    w(f"DELETE w FROM watchlists w JOIN stores s ON s.id = w.store_id WHERE s.domain IN ({domaines});")
    w("DELETE FROM watchlists WHERE user_id = @demo_user;")
    w("DELETE FROM events WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM price_snapshots WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM products WHERE id IN (SELECT id FROM demo_products);")
    w(f"DELETE FROM stores WHERE domain IN ({domaines});")
    w(f"DELETE FROM users WHERE email = {q(DEMO_EMAIL)};")
    w("DROP TEMPORARY TABLE demo_products;")
    w("")
    w("-- ── 2. Compte de démonstration ─────────────────────────────────────────────")
    w(f"INSERT INTO users (email, password) VALUES ({q(DEMO_EMAIL)}, {q(DEMO_HASH)});")
    w("SET @demo_user := LAST_INSERT_ID();")
    w("")
    w("-- ── 3. Boutiques concurrentes (fictives), suivies par le compte de démo ────")
    for b in BOUTIQUES:
        w(f"INSERT INTO stores (domain, platform, last_scanned_at) VALUES "
          f"({q(b.domaine)}, {q(b.plateforme)}, {il_y_a(30)});")
        w(f"SET @s_{b.cle} := LAST_INSERT_ID();")
        w(f"INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES "
          f"(@demo_user, NULL, @s_{b.cle}, {il_y_a(90 * 1440)});")
    w("")
    w("-- ── 4. Produits, relevés de prix et changements détectés ──────────────────")
    numero_ev = 0
    ids_ev: dict[int, str] = {}
    for p in PRODUITS:
        w(f"-- {p.titre} ({PAR_CLE[p.boutique].nom})")
        w(f"INSERT INTO products (store_id, title, url, image, category) VALUES "
          f"(@s_{p.boutique}, {q(p.titre)}, {q(p.url)}, NULL, {q(p.categorie)});")
        w(f"SET {p.var} := LAST_INSERT_ID();")
        premier = minutes(p, p.releves[0][0])
        w(f"INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES "
          f"(@demo_user, {p.var}, NULL, {il_y_a(premier)});")
        valeurs = ",\n  ".join(
            f"({p.var}, {num(prix)}, 'EUR', {'TRUE' if stock else 'FALSE'}, {il_y_a(minutes(p, jours))})"
            for jours, prix, stock in p.releves)
        w(f"INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES\n  {valeurs};")
        for ev in p.evenements:
            numero_ev += 1
            ev["numero"] = numero_ev
            w(f"INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES "
              f"({p.var}, {q(ev['type'])}, {num(ev['ancien'])}, {num(ev['nouveau'])}, {il_y_a(ev['m'])});")
            ids_ev[numero_ev] = f"@e{numero_ev}"
            w(f"SET @e{numero_ev} := LAST_INSERT_ID();")
        w("")
    w("-- ── 5. Alertes et historique des alertes déclenchées (emails envoyés) ─────")
    for i, a in enumerate(ALERTES, start=1):
        p = PRODUIT[a.produit]
        w(f"INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES "
          f"(@demo_user, {p.var}, {q(a.type)}, {num(a.seuil)}, 'EMAIL', {'TRUE' if a.active else 'FALSE'}, "
          f"{il_y_a(a.creee_il_y_a * 1440)});")
        w(f"SET @a{i} := LAST_INSERT_ID();")
        if not a.active:
            continue
        for ev in p.evenements:
            if ev["m"] >= a.creee_il_y_a * 1440 or not alerte_declenchee(a, ev):
                continue
            # Ruptures / retours en stock : ancien et nouveau prix = dernier prix relevé (AlertDispatcher)
            ancien = ev["ancien"] if ev["ancien"] is not None or ev["nouveau"] is not None else ev["prix"]
            nouveau = ev["nouveau"] if ev["nouveau"] is not None else ev["prix"]
            w("INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, "
              "old_value, new_value, currency, triggered_at) VALUES "
              f"(@demo_user, @a{i}, {p.var}, {ids_ev[ev['numero']]}, {q(ev['type'])}, 'EMAIL', TRUE, "
              f"{num(ancien)}, {num(nouveau)}, 'EUR', {il_y_a(ev['m'])});")
    w("")
    w("COMMIT;")
    return "\n".join(l) + "\n"


# ── Pages produit des boutiques fictives ─────────────────────────────────────
STYLE = """
  :root { color-scheme: light; --accent: #1f6feb; }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: system-ui, -apple-system, "Segoe UI", sans-serif; background: #f5f6f8; color: #1d2330; }
  header { background: #fff; border-bottom: 1px solid #e3e6eb; padding: 14px 16px; }
  header strong { font-size: 1.2rem; }
  main { max-width: 760px; margin: 24px auto; padding: 0 16px; }
  .carte { background: #fff; border: 1px solid #e3e6eb; border-radius: 12px; padding: 24px; }
  h1 { font-size: 1.5rem; margin: 0 0 8px; }
  .prix { font-size: 2rem; font-weight: 700; margin: 16px 0 4px; }
  .stock { font-weight: 600; } .ok { color: #1a7f37; } .ko { color: #cf222e; }
  .note { margin-top: 20px; font-size: .9rem; color: #57606a; }
  ul { padding-left: 20px; } li { margin: 6px 0; } a { color: var(--accent); }
"""


def page_produit(p: Produit) -> str:
    b = PAR_CLE[p.boutique]
    _, prix, stock = p.releves[-1]
    donnees = {
        "@context": "https://schema.org",
        "@type": "Product",
        "name": p.titre,
        "category": p.categorie,
        "offers": {
            "@type": "Offer",
            "url": p.url,
            "price": f"{prix:.2f}",
            "priceCurrency": "EUR",
            "availability": "https://schema.org/" + ("InStock" if stock else "OutOfStock"),
        },
    }
    prix_fr = f"{prix:,.2f}".replace(",", " ").replace(".", ",")
    e = html.escape
    return f"""<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{e(p.titre)} | {e(b.nom)}</title>
<meta property="og:title" content="{e(p.titre)}">
<meta property="og:site_name" content="{e(b.nom)}">
<meta property="product:price:amount" content="{prix:.2f}">
<meta property="product:price:currency" content="EUR">
<script type="application/ld+json">{json.dumps(donnees, ensure_ascii=False)}</script>
<style>{STYLE}</style>
</head>
<body>
<header><strong>{e(b.nom)}</strong> · boutique fictive</header>
<main>
  <div class="carte">
    <h1>{e(p.titre)}</h1>
    <div>{e(p.categorie)}</div>
    <div class="prix">{prix_fr} €</div>
    <div class="stock {'ok' if stock else 'ko'}">{'En stock' if stock else 'Rupture de stock'}</div>
    <p class="note">Page de démonstration SpyLens : boutique et prix fictifs.
      Ouvrez l'extension SpyLens sur cette page pour voir l'historique, la prévision et la comparaison.
      <br><a href="../index.html">Tous les produits de démonstration</a></p>
  </div>
</main>
</body>
</html>
"""


def page_index() -> str:
    e = html.escape
    blocs = []
    for b in BOUTIQUES:
        lignes = "\n".join(
            f'      <li><a href="{p.boutique}/{p.slug}.html">{e(p.titre)}</a></li>'
            for p in PRODUITS if p.boutique == b.cle)
        blocs.append(f"    <h2>{e(b.nom)} <small>({e(b.domaine)})</small></h2>\n    <ul>\n{lignes}\n    </ul>")
    contenu = "\n".join(blocs)
    return f"""<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Boutiques de démonstration</title>
<style>{STYLE}</style>
</head>
<body>
<header><strong>SpyLens</strong> · boutiques de démonstration</header>
<main>
  <div class="carte">
    <p>Trois boutiques fictives, chargées par <code>demo/charger-demo.ps1</code>.
      Compte : <code>{DEMO_EMAIL}</code> / <code>{DEMO_MOT_DE_PASSE}</code>.</p>
{contenu}
  </div>
</main>
</body>
</html>
"""


def main() -> None:
    for i, p in enumerate(PRODUITS):
        p.index = i
        deduire_evenements(p)

    SQL_SORTIE.write_text(generer_sql(), encoding="utf-8", newline="\n")

    for b in BOUTIQUES:
        (PAGES_SORTIE / b.cle).mkdir(parents=True, exist_ok=True)
    for p in PRODUITS:
        (PAGES_SORTIE / p.boutique / f"{p.slug}.html").write_text(page_produit(p), encoding="utf-8", newline="\n")
    (PAGES_SORTIE / "index.html").write_text(page_index(), encoding="utf-8", newline="\n")

    evenements = [ev for p in PRODUITS for ev in p.evenements]
    anomalies = [(p.cle, ev["nouveau"], ev["ancien"]) for p in PRODUITS for ev in p.evenements
                 if ev["type"] == "PRICE_ANOMALY"]
    print(f"{len(BOUTIQUES)} boutiques, {len(PRODUITS)} produits, "
          f"{sum(len(p.releves) for p in PRODUITS)} relevés, {len(evenements)} événements")
    print("Prix anormaux :", anomalies)
    print(f"SQL   : {SQL_SORTIE.relative_to(RACINE)}")
    print(f"Pages : {PAGES_SORTIE.relative_to(RACINE)} ({len(PRODUITS) + 1} fichiers)")


if __name__ == "__main__":
    main()
