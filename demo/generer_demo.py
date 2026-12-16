"""SpyLens — générateur du jeu de données de démonstration (US33).

Produit deux choses, toujours identiques d'une exécution à l'autre :
  - demo/donnees-demo.sql : le script SQL chargé par demo/charger-demo.ps1 (ou .sh) ;
  - spylens-dashboard/public/demo/ : les trois boutiques fictives (portail, accueil de chaque
    boutique, fiches produit, illustrations), servies par le dashboard
    (http://localhost:5173/demo/index.html) pour montrer l'extension Chrome sans internet.
    Mise en page : demo/vitrine.py.

Compte : les données vont dans le compte de démonstration (créé s'il n'existe pas) ou, avec
« charger-demo.ps1 -Email … », dans un compte existant. Seules les données de démonstration
sont remplacées : le compte, son mot de passe et ses vrais produits suivis ne changent pas.

Les dates sont relatives au moment du chargement (UTC_TIMESTAMP() - n minutes) : l'historique
se termine toujours « aujourd'hui », même si la démo est chargée des semaines plus tard.

Les événements (baisses, hausses, ruptures, prix anormaux) et l'historique des alertes sont
déduits des relevés de prix avec les mêmes règles que le backend (ChangeDetector,
PriceAnomalyDetector, AlertDispatcher) : les données sont celles que l'application aurait
produites elle-même.

Usage (depuis la racine du dépôt) :  python demo/generer_demo.py
"""

from __future__ import annotations

import shutil
import sys
from dataclasses import dataclass, field
from decimal import ROUND_HALF_UP, Decimal
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import vitrine  # noqa: E402  (mise en page des boutiques, même dossier)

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
    sigle: str
    couleur: str
    couleur_fonce: str
    slogan: str
    bandeau: str

    def vue(self) -> vitrine.BoutiqueVue:
        return vitrine.BoutiqueVue(self.cle, self.nom, self.domaine, self.sigle, self.couleur,
                                   self.couleur_fonce, self.slogan, self.bandeau)


BOUTIQUES = [
    Boutique("techmarket", "techmarket.example", "TechMarket", "GENERIC", "TM", "#2563eb", "#1e3a8a",
             "La tech au meilleur prix", "Livraison offerte dès 49 € · Retours gratuits sous 30 jours"),
    Boutique("electroplus", "electroplus.example", "ElectroPlus", "SHOPIFY", "E+", "#ea580c", "#9a3412",
             "L'électronique en plus simple", "Expédition en 24 h · Paiement en 3 fois sans frais"),
    Boutique("numeriko", "numeriko.example", "Numériko", "GENERIC", "N", "#059669", "#065f46",
             "Le numérique malin", "Retrait gratuit en magasin · Garantie 2 ans sur tout le site"),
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

    @property
    def famille(self) -> str:
        suffixe = self.cle.split("-", 1)[1]
        return {"iphone256": "iphone", "tab": "tablette", "switch": "console", "mx": "souris"}.get(suffixe, suffixe)

    @property
    def image(self) -> str:
        return f"{URL_PAGES}/img/{self.famille}.svg"

    def vue(self) -> vitrine.ProduitVue:
        prix, stock = self.releves[-1][1], self.releves[-1][2]
        precedent = self.releves[-2][1] if len(self.releves) > 1 else None
        return vitrine.ProduitVue(
            titre=self.titre, slug=self.slug, famille=self.famille, categorie=self.categorie,
            url=self.url, image_url=self.image, prix=prix,
            ancien_prix=precedent if precedent is not None and precedent > prix else None,
            en_stock=stock,
            note=round(4.2 + (self.index * 3 % 7) / 10, 1),
            nb_avis=37 + (self.index * 53) % 260,
            boutique=PAR_CLE[self.boutique].vue())


def r(*points) -> list[tuple[int, float, bool]]:
    """Raccourci : (jours, prix) ou (jours, prix, en_stock)."""
    return [(p[0], p[1], p[2] if len(p) > 2 else True) for p in points]


def baisse_reguliere(debut: int, prix: float, pas: float, tous_les: int) -> list[tuple[int, float]]:
    """Baisse régulière : -`pas` € tous les `tous_les` jours, de `debut` jours avant aujourd'hui à aujourd'hui."""
    return [(j, round(prix - pas * k, 2)) for k, j in enumerate(range(debut, -1, -tous_les))]


def promo_hebdo(debuts: tuple[int, ...], prix: float, promo: float, duree: int = 2) -> list[tuple[int, float]]:
    """Promotion qui revient chaque semaine : `promo` € pendant `duree` jours, puis retour à `prix`."""
    return [x for d in debuts for x in ((d, promo), (d - duree, prix))]


PRODUITS = [
    # ── Casque Sony : vendu dans les 3 boutiques (comparaison), promo inhabituelle chez TechMarket
    Produit("tm-sony", "techmarket", "Casque Sony WH-1000XM5 Noir", "casque-sony-wh-1000xm5", "Audio",
            r((89, 379.99), (71, 369.99), (58, 359.99), (44, 349.99), (31, 339.99),
              (21, 299.99), (17, 339.99), (9, 329.99), (3, 319.99))),
    Produit("ep-sony", "electroplus", "Sony WH-1000XM5 Casque sans fil Noir",
            "sony-wh-1000xm5-noir", "Audio",
            r((88, 389.00), (66, 379.00), (50, 369.00), (35, 359.00), (20, 329.00), (14, 349.00), (6, 344.00))),
    # Numériko : promotion de 2 jours qui revient chaque semaine depuis un mois → la probabilité de
    # baisse (XGBoost) est forte : la prochaine promotion est attendue dans les jours qui viennent
    Produit("nk-sony", "numeriko", "Casque sans fil Sony WH-1000XM5 - noir", "casque-sans-fil-sony-wh-1000xm5",
            "Audio",
            r((85, 374.90), (60, 354.90), (40, 339.90), *promo_hebdo((33, 26, 19, 12, 5), 339.90, 299.90))),
    # ── iPhone 15 : le 256 Go ne doit PAS être apparié au 128 Go (stockage différent)
    Produit("tm-iphone", "techmarket", "Apple iPhone 15 128 Go Noir", "apple-iphone-15-128-go-noir",
            "Smartphones",
            r((89, 969.00), (62, 929.00), (38, 899.00), (12, 879.00))),
    # ElectroPlus : baisse régulière depuis un mois (-10 € tous les 3 jours) → la prévision ARIMA
    # prolonge la pente et la probabilité de baisse (XGBoost) est forte
    Produit("ep-iphone", "electroplus", "iPhone 15 128 Go - Noir - Apple", "iphone-15-128-go-noir",
            "Smartphones",
            r((87, 959.00), (70, 949.00), (45, 909.00), *baisse_reguliere(30, 899.00, 10.00, 3))),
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
    AlerteDemo("ep-iphone", "PRICE_DROP", 4.0, 75),  # seuil : pas un email à chaque petite baisse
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
    w("-- Relançable : seules les données de démonstration précédentes sont remplacées.")
    w(f"-- Compte : @demo_email (défini par le script de chargement), sinon {DEMO_EMAIL} / {DEMO_MOT_DE_PASSE}")
    w("")
    w("SET NAMES utf8mb4;")
    w("START TRANSACTION;")
    w("")
    w("-- ── 1. Compte qui reçoit la démonstration ─────────────────────────────────")
    w(f"SET @demo_email := IFNULL(@demo_email, {q(DEMO_EMAIL)});")
    w("-- Le compte de démonstration est créé s'il n'existe pas ; un autre compte doit déjà exister")
    w(f"INSERT IGNORE INTO users (email, password) SELECT {q(DEMO_EMAIL)}, {q(DEMO_HASH)} FROM DUAL "
      f"WHERE @demo_email = {q(DEMO_EMAIL)};")
    w("SET @demo_user := (SELECT id FROM users WHERE email = @demo_email);")
    w("-- Compte introuvable : erreur explicite, rien n'est modifié")
    w("DROP TEMPORARY TABLE IF EXISTS demo_verification;")
    w("CREATE TEMPORARY TABLE demo_verification (compte_introuvable_creez_le_d_abord BIGINT NOT NULL);")
    w("INSERT INTO demo_verification VALUES (@demo_user);")
    w("DROP TEMPORARY TABLE demo_verification;")
    w("")
    w("-- ── 2. Supprimer la démonstration précédente (le compte et ses vrais produits restent) ──")
    w("DROP TEMPORARY TABLE IF EXISTS demo_products;")
    w("CREATE TEMPORARY TABLE demo_products AS")
    w("  SELECT p.id FROM products p JOIN stores s ON s.id = p.store_id")
    w(f"  WHERE s.domain IN ({domaines}) OR p.url LIKE {q(URL_PAGES + '/%')};")
    w("DELETE FROM alert_notifications WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM alerts WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM product_matches WHERE product_a_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM product_matches WHERE product_b_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM watchlists WHERE product_id IN (SELECT id FROM demo_products);")
    w(f"DELETE w FROM watchlists w JOIN stores s ON s.id = w.store_id WHERE s.domain IN ({domaines});")
    w("DELETE FROM events WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM price_snapshots WHERE product_id IN (SELECT id FROM demo_products);")
    w("DELETE FROM products WHERE id IN (SELECT id FROM demo_products);")
    w(f"DELETE FROM stores WHERE domain IN ({domaines});")
    w("DROP TEMPORARY TABLE demo_products;")
    w("")
    w("-- ── 3. Boutiques concurrentes (fictives), suivies par le compte ────────────")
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
          f"(@s_{p.boutique}, {q(p.titre)}, {q(p.url)}, {q(p.image)}, {q(p.categorie)});")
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


# ── Boutiques fictives : pages et illustrations (mise en page dans demo/vitrine.py) ──
def generer_pages() -> int:
    """Réécrit tout le dossier public/demo du dashboard. Renvoie le nombre de fichiers."""
    if PAGES_SORTIE.exists():
        shutil.rmtree(PAGES_SORTIE)
    (PAGES_SORTIE / "img").mkdir(parents=True)
    fichiers: dict[Path, str] = {PAGES_SORTIE / "boutique.css": vitrine.CSS}
    for famille, svg in vitrine.ILLUSTRATIONS.items():
        fichiers[PAGES_SORTIE / "img" / f"{famille}.svg"] = svg
    portail = []
    for b in BOUTIQUES:
        (PAGES_SORTIE / b.cle).mkdir()
        vues = [p.vue() for p in PRODUITS if p.boutique == b.cle]
        portail.append((b.vue(), vues))
        fichiers[PAGES_SORTIE / b.cle / "index.html"] = vitrine.page_boutique(b.vue(), vues)
        for v in vues:
            autres = [o for o in vues if o.slug != v.slug]
            fichiers[PAGES_SORTIE / b.cle / f"{v.slug}.html"] = vitrine.page_produit(v, autres)
    fichiers[PAGES_SORTIE / "index.html"] = vitrine.page_portail(portail)
    for chemin, contenu in fichiers.items():
        chemin.write_text(contenu, encoding="utf-8", newline="\n")
    return len(fichiers)


def main() -> None:
    for i, p in enumerate(PRODUITS):
        p.index = i
        deduire_evenements(p)

    SQL_SORTIE.write_text(generer_sql(), encoding="utf-8", newline="\n")

    nb_fichiers = generer_pages()

    evenements = [ev for p in PRODUITS for ev in p.evenements]
    anomalies = [(p.cle, ev["nouveau"], ev["ancien"]) for p in PRODUITS for ev in p.evenements
                 if ev["type"] == "PRICE_ANOMALY"]
    print(f"{len(BOUTIQUES)} boutiques, {len(PRODUITS)} produits, "
          f"{sum(len(p.releves) for p in PRODUITS)} relevés, {len(evenements)} événements")
    print("Prix anormaux :", anomalies)
    print(f"SQL   : {SQL_SORTIE.relative_to(RACINE)}")
    print(f"Pages : {PAGES_SORTIE.relative_to(RACINE)} ({nb_fichiers} fichiers)")


if __name__ == "__main__":
    main()
