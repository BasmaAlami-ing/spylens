"""SpyLens — pages des boutiques fictives de la démonstration (US33).

Appelé par demo/generer_demo.py. Produit, dans spylens-dashboard/public/demo/ :
  - index.html            portail des trois boutiques ;
  - <boutique>/index.html page d'accueil de chaque boutique ;
  - <boutique>/<produit>.html fiche produit, avec données structurées JSON-LD (lues par l'extension) ;
  - boutique.css          feuille de style commune ;
  - img/<famille>.svg     illustrations originales des produits (aucune photo de marque).

Les boutiques sont fictives et le disent sur chaque page : rien n'y est réellement vendu.
"""

from __future__ import annotations

import html
import json
from dataclasses import dataclass

e = html.escape


# ── Données affichées ─────────────────────────────────────────────────────────

@dataclass(frozen=True)
class BoutiqueVue:
    cle: str
    nom: str
    domaine: str
    sigle: str          # logo : 2 lettres
    couleur: str        # couleur principale
    couleur_fonce: str
    slogan: str
    bandeau: str        # message en haut de page


@dataclass(frozen=True)
class ProduitVue:
    titre: str
    slug: str
    famille: str        # sony, iphone, tablette, console, dyson, souris
    categorie: str
    url: str            # adresse absolue de la fiche (identique à celle de la base)
    image_url: str      # adresse absolue de l'illustration
    prix: float
    ancien_prix: float | None   # prix avant la dernière baisse (affiché barré)
    en_stock: bool
    note: float
    nb_avis: int
    boutique: BoutiqueVue


@dataclass(frozen=True)
class Fiche:
    marque: str
    description: str
    caracteristiques: list[tuple[str, str]]
    avis: list[tuple[str, int, str]]   # (prénom, note sur 5, texte)


FICHES: dict[str, Fiche] = {
    "sony": Fiche(
        "Sony",
        "Casque sans fil à réduction de bruit active : huit microphones et deux processeurs filtrent les bruits "
        "du quotidien, des transports à l'open space. Arceau léger, coussinets en similicuir souple et "
        "appels clairs grâce à la captation de la voix par intelligence artificielle.",
        [("Type", "Circum-auriculaire, sans fil"), ("Réduction de bruit", "Active, 8 microphones"),
         ("Autonomie", "Jusqu'à 30 h"), ("Recharge rapide", "3 min pour 3 h d'écoute"),
         ("Connectivité", "Bluetooth 5.2, multipoint"), ("Poids", "250 g"), ("Couleur", "Noir")],
        [("Julien", 5, "Réduction de bruit bluffante dans le train, et très confortable sur plusieurs heures."),
         ("Sarah", 4, "Excellent son. L'étui pourrait être plus compact."),
         ("Karim", 5, "Les appels sont bien plus clairs qu'avec mon ancien casque.")]),
    "iphone": Fiche(
        "Apple",
        "Écran Super Retina XDR de 6,1 pouces, puce A16 Bionic et appareil photo principal de 48 Mpx pour des "
        "photos détaillées de jour comme de nuit. Port USB-C et Dynamic Island pour suivre vos activités en cours.",
        [("Écran", "6,1\" Super Retina XDR OLED"), ("Puce", "A16 Bionic"),
         ("Appareil photo", "48 Mpx + ultra grand-angle 12 Mpx"), ("Connecteur", "USB-C"),
         ("Résistance", "IP68"), ("Couleur", "Noir")],
        [("Camille", 5, "Les photos de nuit sont vraiment meilleures que sur mon ancien modèle."),
         ("Thomas", 4, "Très fluide, enfin l'USB-C. Autonomie correcte."),
         ("Nadia", 5, "Reçu en 24 h, parfaitement emballé.")]),
    "tablette": Fiche(
        "Samsung",
        "Tablette de 10,9 pouces avec stylet S Pen inclus, idéale pour prendre des notes, dessiner ou regarder "
        "des séries. Résistante à l'eau et à la poussière (IP68), avec une grande batterie pour toute la journée.",
        [("Écran", "10,9\", 90 Hz"), ("Stockage", "128 Go, extensible par microSD"), ("Mémoire", "6 Go"),
         ("Connectivité", "Wi-Fi 6"), ("Stylet", "S Pen inclus"), ("Batterie", "8 000 mAh"), ("Couleur", "Gris")],
        [("Léa", 5, "Le S Pen inclus change tout pour mes cours."),
         ("Marc", 4, "Bon écran, un peu lourde pour lire au lit."),
         ("Inès", 4, "Très bon rapport qualité-prix.")]),
    "console": Fiche(
        "Nintendo",
        "Console de jeu hybride avec écran OLED de 7 pouces aux couleurs éclatantes. Jouez sur la télévision, "
        "sur une table grâce au pied réglable, ou en mode portable. Station d'accueil avec port réseau incluse.",
        [("Écran", "7\" OLED"), ("Stockage", "64 Go"), ("Modes", "TV, sur table, portable"),
         ("Autonomie", "4,5 à 9 h"), ("Contenu", "Console, 2 manettes, station d'accueil"), ("Couleur", "Blanc")],
        [("Hugo", 5, "L'écran OLED est superbe, les couleurs ressortent vraiment."),
         ("Emma", 5, "Parfait pour jouer à deux dans le train."),
         ("Yanis", 4, "Très bien, mais pensez à prendre une carte microSD.")]),
    "dyson": Fiche(
        "Dyson",
        "Aspirateur balai sans fil avec tête laser qui révèle la poussière invisible et capteur piézoélectrique "
        "qui compte les particules aspirées. Jusqu'à 60 minutes d'autonomie et filtration de toute la machine.",
        [("Type", "Aspirateur balai sans fil"), ("Autonomie", "Jusqu'à 60 min"), ("Puissance", "240 AW"),
         ("Capteur", "Piézoélectrique, écran LCD"), ("Tête laser", "Oui"), ("Bac", "0,76 L"), ("Poids", "3,1 kg")],
        [("Claire", 5, "La tête laser montre toute la poussière, on ne nettoie plus pareil."),
         ("Paul", 4, "Très puissant. Un peu lourd pour les plafonds."),
         ("Sofia", 5, "L'autonomie suffit largement pour tout l'appartement.")]),
    "souris": Fiche(
        "Logitech",
        "Souris sans fil ergonomique avec clics silencieux et capteur 8 000 DPI qui fonctionne même sur le verre. "
        "Molette électromagnétique ultra-rapide et boutons programmables pour gagner du temps au quotidien.",
        [("Capteur", "8 000 DPI, fonctionne sur verre"), ("Clics", "Silencieux"), ("Molette", "Électromagnétique"),
         ("Connexion", "Bluetooth ou récepteur USB"), ("Autonomie", "Jusqu'à 70 jours"), ("Recharge", "USB-C"),
         ("Couleur", "Graphite")],
        [("Antoine", 5, "La meilleure souris que j'ai eue pour travailler."),
         ("Lucie", 5, "Les clics silencieux sont parfaits en open space."),
         ("Mehdi", 4, "Très confortable, un peu grande pour les petites mains.")]),
}


# ── Mise en forme ─────────────────────────────────────────────────────────────

def euros(v: float) -> str:
    return f"{v:,.2f}".replace(",", " ").replace(".", ",") + " €"


def etoiles(note: float) -> str:
    pleines = int(round(note))
    return "★" * pleines + "☆" * (5 - pleines)


def remise(ancien: float, prix: float) -> str:
    return f"−{round((ancien - prix) * 100 / ancien)} %"


def entete(b: BoutiqueVue, prefixe: str) -> str:
    """Bandeau, en-tête et menu d'une boutique. prefixe : chemin vers le dossier de la boutique."""
    categories = ["Audio", "Smartphones", "Tablettes", "Consoles", "Électroménager", "Accessoires"]
    menu = "".join(f'<a href="{prefixe}index.html#{e(c)}">{e(c)}</a>' for c in categories)
    return f"""
<div class="fictive">Boutique fictive · démonstration SpyLens : aucun produit n'est réellement vendu.</div>
<div class="bandeau">{e(b.bandeau)}</div>
<header class="entete">
  <div class="entete__in">
    <a class="logo" href="{prefixe}index.html"><span class="logo__sigle">{e(b.sigle)}</span>{e(b.nom)}</a>
    <form class="recherche" onsubmit="return false"><input type="search" placeholder="Rechercher un produit, une marque…" aria-label="Rechercher"><button type="submit">Rechercher</button></form>
    <nav class="outils"><a href="{prefixe}index.html">Mon compte</a><a href="{prefixe}index.html" class="panier">Panier <span>0</span></a></nav>
  </div>
  <nav class="menu"><div class="menu__in">{menu}</div></nav>
</header>"""


def pied(b: BoutiqueVue) -> str:
    return f"""
<footer class="pied">
  <div class="pied__in">
    <div><strong>{e(b.nom)}</strong><p>{e(b.slogan)}</p></div>
    <div><strong>Service client</strong><p>Livraison et retours<br>Garantie 2 ans<br>Nous contacter</p></div>
    <div><strong>Paiement sécurisé</strong><p>Carte bancaire · PayPal<br>Paiement en 3 fois sans frais</p></div>
  </div>
  <p class="pied__mention">© 2026 {e(b.nom)} ({e(b.domaine)}) · Boutique fictive créée pour la démonstration de SpyLens.
  Les prix et les avis sont inventés ; les marques citées appartiennent à leurs propriétaires.</p>
</footer>"""


def theme(b: BoutiqueVue) -> str:
    return f'style="--accent:{b.couleur};--accent-fonce:{b.couleur_fonce}"'


def carte_produit(p: ProduitVue, lien: str, image: str) -> str:
    ancien = f'<span class="carte__ancien">{euros(p.ancien_prix)}</span>' if p.ancien_prix else ""
    badge = f'<span class="badge badge--promo">{remise(p.ancien_prix, p.prix)}</span>' if p.ancien_prix else ""
    stock = "" if p.en_stock else '<span class="badge badge--rupture">Rupture</span>'
    return f"""<a class="carte" href="{lien}">
  <div class="carte__image">{badge}{stock}<img src="{image}" alt="{e(p.titre)}" loading="lazy"></div>
  <div class="carte__titre">{e(p.titre)}</div>
  <div class="carte__note">{etoiles(p.note)} <span>({p.nb_avis})</span></div>
  <div class="carte__prix">{euros(p.prix)} {ancien}</div>
</a>"""


def document(titre: str, corps: str, attributs_body: str, css: str, tete: str = "") -> str:
    return f"""<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{e(titre)}</title>
<link rel="stylesheet" href="{css}">
{tete}</head>
<body {attributs_body}>
{corps}
</body>
</html>
"""


# ── Pages ─────────────────────────────────────────────────────────────────────

def page_produit(p: ProduitVue, autres: list[ProduitVue]) -> str:
    b = p.boutique
    f = FICHES[p.famille]
    donnees = {
        "@context": "https://schema.org",
        "@type": "Product",
        "name": p.titre,
        "image": p.image_url,
        "brand": {"@type": "Brand", "name": f.marque},
        "category": p.categorie,
        "description": f.description,
        "aggregateRating": {"@type": "AggregateRating", "ratingValue": p.note, "reviewCount": p.nb_avis},
        "offers": {
            "@type": "Offer",
            "url": p.url,
            "price": f"{p.prix:.2f}",
            "priceCurrency": "EUR",
            "availability": "https://schema.org/" + ("InStock" if p.en_stock else "OutOfStock"),
            "seller": {"@type": "Organization", "name": b.nom},
        },
    }
    meta = f"""<meta property="og:type" content="product">
<meta property="og:title" content="{e(p.titre)}">
<meta property="og:site_name" content="{e(b.nom)}">
<meta property="og:image" content="{e(p.image_url)}">
<meta property="product:price:amount" content="{p.prix:.2f}">
<meta property="product:price:currency" content="EUR">
<script type="application/ld+json">{json.dumps(donnees, ensure_ascii=False)}</script>
"""
    image = f"../img/{p.famille}.svg"
    prix_ancien = (f'<span class="prix__ancien">{euros(p.ancien_prix)}</span>'
                   f'<span class="badge badge--promo">{remise(p.ancien_prix, p.prix)}</span>') if p.ancien_prix else ""
    stock = ('<p class="stock stock--ok">● En stock · expédié sous 24 h</p><p class="livraison">Livraison estimée : demain, '
             'offerte dès 49 €</p>') if p.en_stock else (
             '<p class="stock stock--ko">● Rupture de stock</p><p class="livraison">Prévenez-moi dès le retour en stock</p>')
    caracs = "".join(f"<tr><th>{e(k)}</th><td>{e(v)}</td></tr>" for k, v in [("Marque", f.marque)] + f.caracteristiques)
    avis = "".join(
        f'<div class="avis"><div class="avis__tete"><span class="avis__auteur">{e(nom)}</span>'
        f'<span class="etoiles">{etoiles(note)}</span><span class="avis__date">il y a {3 + 4 * i} jours · achat vérifié</span></div>'
        f"<p>{e(texte)}</p></div>"
        for i, (nom, note, texte) in enumerate(f.avis))
    similaires = "".join(carte_produit(o, f"{o.slug}.html", f"../img/{o.famille}.svg") for o in autres[:4])
    bouton = ('<button class="ajout" type="button" onclick="alert(\'Boutique fictive : aucun achat possible.\')">'
              'Ajouter au panier</button>') if p.en_stock else '<button class="ajout" type="button" disabled>Indisponible</button>'

    corps = f"""{entete(b, "")}
<main class="page">
  <nav class="ariane"><a href="index.html">Accueil</a> › <a href="index.html#{e(p.categorie)}">{e(p.categorie)}</a> › <span>{e(p.titre)}</span></nav>
  <section class="fiche">
    <div class="galerie">
      <div class="galerie__principale"><img src="{image}" alt="{e(p.titre)}"></div>
      <div class="galerie__vignettes"><span class="vignette"><img src="{image}" alt=""></span><span class="vignette vue2"><img src="{image}" alt=""></span><span class="vignette vue3"><img src="{image}" alt=""></span></div>
    </div>
    <div class="achat">
      <div class="marque">{e(f.marque)}</div>
      <h1>{e(p.titre)}</h1>
      <div class="note"><span class="etoiles">{etoiles(p.note)}</span> {str(p.note).replace(".", ",")}/5 · <a href="#avis">{p.nb_avis} avis</a></div>
      <div class="prix"><span class="prix__actuel">{euros(p.prix)}</span>{prix_ancien}</div>
      <p class="ttc">Prix TTC · ou 3 × {euros(p.prix / 3)} sans frais</p>
      {stock}
      <div class="panier-ligne"><input type="number" value="1" min="1" aria-label="Quantité">{bouton}<button class="favori" type="button" aria-label="Ajouter aux favoris">♡</button></div>
      <ul class="rassurance"><li>🔒 Paiement sécurisé</li><li>↩ Retour gratuit sous 30 jours</li><li>🛡 Garantie 2 ans</li><li>🚚 Vendu et expédié par {e(b.nom)}</li></ul>
    </div>
  </section>
  <section class="bloc"><h2>Description</h2><p>{e(f.description)}</p></section>
  <section class="bloc"><h2>Caractéristiques</h2><table class="caracs">{caracs}</table></section>
  <section class="bloc" id="avis"><h2>Avis clients <span class="etoiles">{etoiles(p.note)}</span> <small>{str(p.note).replace(".", ",")}/5 · {p.nb_avis} avis</small></h2>{avis}</section>
  <section class="bloc"><h2>Vous aimerez aussi</h2><div class="grille">{similaires}</div></section>
</main>
{pied(b)}"""
    return document(f"{p.titre} | {b.nom}", corps, theme(b), "../boutique.css", meta)


def page_boutique(b: BoutiqueVue, produits: list[ProduitVue]) -> str:
    par_categorie: dict[str, list[ProduitVue]] = {}
    for p in produits:
        par_categorie.setdefault(p.categorie, []).append(p)
    promos = [p for p in produits if p.ancien_prix]
    rayons = "".join(
        f'<section class="bloc" id="{e(cat)}"><h2>{e(cat)}</h2><div class="grille">'
        + "".join(carte_produit(p, f"{p.slug}.html", f"../img/{p.famille}.svg") for p in liste)
        + "</div></section>"
        for cat, liste in par_categorie.items())
    offres = ("<section class=\"bloc\"><h2>Les bonnes affaires du moment</h2><div class=\"grille\">"
              + "".join(carte_produit(p, f"{p.slug}.html", f"../img/{p.famille}.svg") for p in promos)
              + "</div></section>") if promos else ""
    corps = f"""{entete(b, "")}
<main class="page">
  <section class="hero">
    <div><p class="hero__sur">{e(b.nom)}</p><h1>{e(b.slogan)}</h1>
    <p>High-tech, audio, consoles et maison : les grandes marques livrées chez vous en 24 h.</p>
    <a class="hero__bouton" href="#{e(produits[0].categorie)}">Voir les produits</a></div>
    <img src="../img/{produits[0].famille}.svg" alt="">
  </section>
  {offres}
  {rayons}
</main>
{pied(b)}"""
    return document(f"{b.nom} · {b.slogan}", corps, theme(b), "../boutique.css")


def page_portail(boutiques: list[tuple[BoutiqueVue, list[ProduitVue]]]) -> str:
    cartes = "".join(f"""<a class="vitrine" href="{b.cle}/index.html" {theme(b)}>
  <div class="vitrine__tete"><span class="logo__sigle">{e(b.sigle)}</span><div><strong>{e(b.nom)}</strong><span>{e(b.domaine)}</span></div></div>
  <p>{e(b.slogan)}</p>
  <div class="vitrine__images">{"".join(f'<img src="img/{p.famille}.svg" alt="">' for p in produits[:4])}</div>
  <span class="vitrine__lien">{len(produits)} produits · visiter la boutique →</span>
</a>""" for b, produits in boutiques)
    corps = f"""<main class="portail">
  <h1>Boutiques de démonstration</h1>
  <p class="portail__intro">Trois boutiques en ligne <strong>fictives</strong>, concurrentes, qui vendent les mêmes produits.
  SpyLens surveille leurs prix depuis 90 jours. Ouvrez une fiche produit, puis l'extension SpyLens : historique,
  prévision, probabilité de baisse et comparaison des trois boutiques s'affichent.</p>
  <div class="portail__grille">{cartes}</div>
  <p class="portail__note">Données chargées par <code>demo/charger-demo.ps1</code>, dans le compte de démonstration
  (<code>demo@spylens.test</code> / <code>spylens-demo</code>) ou dans votre compte (<code>-Email</code>).
  Rien n'est réellement vendu ; les marques citées appartiennent à leurs propriétaires.</p>
</main>"""
    return document("Boutiques de démonstration · SpyLens", corps, 'class="corps-portail"', "boutique.css")


# ── Feuille de style ──────────────────────────────────────────────────────────

CSS = """/* Boutiques fictives de la démonstration SpyLens (généré par demo/vitrine.py) */
:root { color-scheme: light; --accent: #2563eb; --accent-fonce: #1e3a8a; --texte: #111827; --gris: #6b7280;
        --bord: #e5e7eb; --fond: #f6f7f9; --vert: #15803d; --rouge: #dc2626; }
* { box-sizing: border-box; }
body { margin: 0; font-family: "Segoe UI", system-ui, -apple-system, Arial, sans-serif; color: var(--texte); background: var(--fond); }
a { color: inherit; }
img { max-width: 100%; display: block; }
.fictive { background: #111827; color: #d1d5db; font-size: 12px; text-align: center; padding: 5px 16px; }
.bandeau { background: var(--accent-fonce); color: #fff; font-size: 13px; text-align: center; padding: 7px 16px; }
.entete { background: #fff; border-bottom: 1px solid var(--bord); position: sticky; top: 0; z-index: 5; }
.entete__in { max-width: 1180px; margin: 0 auto; padding: 14px 16px; display: flex; gap: 20px; align-items: center; }
.logo { display: flex; align-items: center; gap: 10px; font-size: 22px; font-weight: 800; text-decoration: none; color: var(--texte); white-space: nowrap; }
.logo__sigle { display: inline-grid; place-items: center; width: 38px; height: 38px; border-radius: 10px; background: var(--accent);
               color: #fff; font-size: 16px; font-weight: 800; flex: none; }
.recherche { flex: 1; display: flex; min-width: 0; }
.recherche input { flex: 1; min-width: 0; padding: 10px 14px; border: 2px solid var(--accent); border-right: 0; border-radius: 10px 0 0 10px; font: inherit; }
.recherche button { padding: 0 18px; border: 0; background: var(--accent); color: #fff; font-weight: 700; border-radius: 0 10px 10px 0; cursor: pointer; }
.outils { display: flex; gap: 18px; font-size: 14px; white-space: nowrap; }
.outils a { text-decoration: none; }
.panier span { display: inline-grid; place-items: center; min-width: 20px; height: 20px; border-radius: 10px; background: var(--accent); color: #fff; font-size: 12px; margin-left: 4px; }
.menu { border-top: 1px solid var(--bord); }
.menu__in { max-width: 1180px; margin: 0 auto; padding: 0 16px; display: flex; gap: 22px; overflow-x: auto; }
.menu a { padding: 11px 0; font-size: 14px; font-weight: 600; text-decoration: none; white-space: nowrap; border-bottom: 3px solid transparent; }
.menu a:hover { border-color: var(--accent); color: var(--accent); }
.page { max-width: 1180px; margin: 0 auto; padding: 18px 16px 40px; }
.ariane { font-size: 13px; color: var(--gris); margin-bottom: 14px; }
.ariane a { color: var(--gris); }
.fiche { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(0, 1fr); gap: 28px; background: #fff; border: 1px solid var(--bord); border-radius: 16px; padding: 24px; }
.galerie__principale { background: #f3f4f6; border-radius: 14px; overflow: hidden; aspect-ratio: 1; }
.galerie__principale img { width: 100%; height: 100%; object-fit: cover; }
.galerie__vignettes { display: flex; gap: 10px; margin-top: 10px; }
.vignette { display: block; width: 76px; height: 76px; border-radius: 10px; border: 2px solid var(--bord); overflow: hidden; background: #f3f4f6; }
.vignette:first-child { border-color: var(--accent); }
.vignette img { width: 100%; height: 100%; object-fit: cover; }
.vue2 img { transform: scale(1.5); transform-origin: 30% 62%; }
.vue3 img { transform: scale(1.7); transform-origin: 72% 40%; }
.marque { color: var(--accent); font-weight: 700; text-transform: uppercase; letter-spacing: .06em; font-size: 13px; }
.achat h1 { font-size: 26px; line-height: 1.25; margin: 6px 0 8px; }
.note { font-size: 14px; color: var(--gris); }
.etoiles { color: #f59e0b; letter-spacing: 1px; }
.prix { display: flex; align-items: center; gap: 12px; margin: 18px 0 2px; flex-wrap: wrap; }
.prix__actuel { font-size: 36px; font-weight: 800; color: var(--accent-fonce); }
.prix__ancien { font-size: 18px; color: var(--gris); text-decoration: line-through; }
.ttc { margin: 0; font-size: 13px; color: var(--gris); }
.badge { display: inline-block; padding: 4px 8px; border-radius: 6px; font-size: 13px; font-weight: 800; color: #fff; }
.badge--promo { background: var(--rouge); }
.badge--rupture { background: #4b5563; }
.stock { font-weight: 700; margin: 16px 0 2px; }
.stock--ok { color: var(--vert); } .stock--ko { color: var(--rouge); }
.livraison { margin: 0; font-size: 14px; color: var(--gris); }
.panier-ligne { display: flex; gap: 10px; margin: 20px 0; }
.panier-ligne input { width: 70px; padding: 10px; border: 1px solid var(--bord); border-radius: 10px; font: inherit; }
.ajout { flex: 1; padding: 13px; border: 0; border-radius: 10px; background: var(--accent); color: #fff; font-size: 16px; font-weight: 800; cursor: pointer; }
.ajout:hover:not(:disabled) { background: var(--accent-fonce); }
.ajout:disabled { background: #9ca3af; cursor: not-allowed; }
.favori { width: 48px; border: 1px solid var(--bord); border-radius: 10px; background: #fff; font-size: 20px; cursor: pointer; }
.rassurance { list-style: none; margin: 0; padding: 14px; display: grid; grid-template-columns: 1fr 1fr; gap: 8px; background: var(--fond); border-radius: 12px; font-size: 13px; }
.bloc { background: #fff; border: 1px solid var(--bord); border-radius: 16px; padding: 22px 24px; margin-top: 18px; }
.bloc h2 { font-size: 20px; margin: 0 0 14px; }
.bloc h2 small { font-size: 14px; color: var(--gris); font-weight: 400; }
.bloc p { line-height: 1.6; margin: 0; }
.caracs { width: 100%; border-collapse: collapse; font-size: 14px; }
.caracs th, .caracs td { text-align: left; padding: 10px 12px; border-bottom: 1px solid var(--bord); }
.caracs th { width: 38%; color: var(--gris); font-weight: 600; background: #fafafa; }
.avis { padding: 12px 0; border-bottom: 1px solid var(--bord); }
.avis:last-child { border-bottom: 0; }
.avis__tete { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; font-size: 14px; margin-bottom: 4px; }
.avis__auteur { font-weight: 700; }
.avis__date { color: var(--gris); font-size: 12px; }
.grille { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 16px; }
.carte { display: block; text-decoration: none; background: #fff; border: 1px solid var(--bord); border-radius: 14px; padding: 12px; transition: box-shadow .15s, transform .15s; }
.carte:hover { box-shadow: 0 8px 24px rgba(0,0,0,.08); transform: translateY(-2px); }
.carte__image { position: relative; background: #f3f4f6; border-radius: 10px; overflow: hidden; aspect-ratio: 1; }
.carte__image img { width: 100%; height: 100%; object-fit: cover; }
.carte__image .badge { position: absolute; top: 8px; left: 8px; }
.carte__image .badge--rupture { left: auto; right: 8px; }
.carte__titre { font-size: 14px; font-weight: 600; margin: 10px 0 4px; line-height: 1.35; min-height: 38px; }
.carte__note { font-size: 13px; color: #f59e0b; }
.carte__note span { color: var(--gris); }
.carte__prix { font-size: 18px; font-weight: 800; color: var(--accent-fonce); margin-top: 4px; }
.carte__ancien { font-size: 13px; color: var(--gris); text-decoration: line-through; font-weight: 400; margin-left: 6px; }
.hero { display: grid; grid-template-columns: 1.3fr 1fr; gap: 24px; align-items: center; background: linear-gradient(120deg, var(--accent-fonce), var(--accent));
        color: #fff; border-radius: 18px; padding: 32px; overflow: hidden; }
.hero h1 { font-size: 34px; margin: 6px 0 10px; line-height: 1.15; }
.hero p { margin: 0; opacity: .92; }
.hero__sur { text-transform: uppercase; letter-spacing: .1em; font-size: 13px; font-weight: 700; }
.hero__bouton { display: inline-block; margin-top: 18px; padding: 12px 20px; border-radius: 10px; background: #fff; color: var(--accent-fonce); font-weight: 800; text-decoration: none; }
.hero img { border-radius: 16px; max-height: 260px; justify-self: end; box-shadow: 0 16px 40px rgba(0,0,0,.25); }
.pied { background: #111827; color: #d1d5db; margin-top: 24px; }
.pied__in { max-width: 1180px; margin: 0 auto; padding: 28px 16px 8px; display: grid; grid-template-columns: repeat(3, 1fr); gap: 24px; font-size: 14px; }
.pied strong { color: #fff; }
.pied p { line-height: 1.7; }
.pied__mention { max-width: 1180px; margin: 0 auto; padding: 0 16px 24px; font-size: 12px; color: #9ca3af; }
.corps-portail { background: linear-gradient(180deg, #eef2ff, #f6f7f9 320px); }
.portail { max-width: 1100px; margin: 0 auto; padding: 40px 16px; }
.portail h1 { font-size: 34px; margin: 0 0 10px; }
.portail__intro { font-size: 16px; line-height: 1.6; color: #374151; max-width: 760px; }
.portail__grille { display: grid; grid-template-columns: repeat(auto-fit, minmax(280px, 1fr)); gap: 20px; margin: 28px 0; }
.vitrine { display: block; text-decoration: none; background: #fff; border: 1px solid var(--bord); border-top: 6px solid var(--accent); border-radius: 18px; padding: 20px; transition: box-shadow .15s, transform .15s; }
.vitrine:hover { box-shadow: 0 12px 30px rgba(0,0,0,.1); transform: translateY(-3px); }
.vitrine__tete { display: flex; gap: 12px; align-items: center; }
.vitrine__tete strong { display: block; font-size: 20px; }
.vitrine__tete span:not(.logo__sigle) { color: var(--gris); font-size: 13px; }
.vitrine p { color: #374151; }
.vitrine__images { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
.vitrine__images img { border-radius: 10px; background: #f3f4f6; aspect-ratio: 1; object-fit: cover; }
.vitrine__lien { display: block; margin-top: 14px; color: var(--accent); font-weight: 700; }
.portail__note { font-size: 13px; color: var(--gris); line-height: 1.6; }
@media (max-width: 860px) {
  .fiche, .hero { grid-template-columns: 1fr; }
  .hero img { justify-self: start; max-height: 200px; }
  .outils { display: none; }
  .pied__in { grid-template-columns: 1fr; }
}
@media (max-width: 560px) {
  .entete__in { flex-wrap: wrap; }
  .recherche { order: 3; flex-basis: 100%; }
  .rassurance { grid-template-columns: 1fr; }
  .achat h1 { font-size: 22px; }
  .prix__actuel { font-size: 30px; }
}
"""


# ── Illustrations originales (SVG) ────────────────────────────────────────────

_FOND = """<defs>
<radialGradient id="fond" cx="50%" cy="38%" r="75%"><stop offset="0" stop-color="#ffffff"/><stop offset="1" stop-color="#e8ecf2"/></radialGradient>
{defs}
</defs>
<rect width="600" height="600" fill="url(#fond)"/>
<ellipse cx="300" cy="530" rx="{ombre}" ry="20" fill="#0f172a" opacity=".10"/>"""


def _svg(defs: str, ombre: int, dessin: str) -> str:
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 600" width="600" height="600">'
            + _FOND.format(defs=defs, ombre=ombre) + dessin + "</svg>\n")


ILLUSTRATIONS: dict[str, str] = {
    # Casque circum-auriculaire noir
    "sony": _svg("""
<linearGradient id="coque" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#4a5059"/><stop offset="1" stop-color="#121418"/></linearGradient>
<linearGradient id="arceau" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#565c66"/><stop offset="1" stop-color="#1c1f24"/></linearGradient>""", 190, """
<path d="M150 330 C150 120 450 120 450 330" fill="none" stroke="url(#arceau)" stroke-width="34" stroke-linecap="round"/>
<path d="M168 318 C172 152 428 152 432 318" fill="none" stroke="#7b828d" stroke-width="5" opacity=".45"/>
<rect x="134" y="300" width="30" height="78" rx="13" fill="#25292f"/>
<rect x="436" y="300" width="30" height="78" rx="13" fill="#25292f"/>
<rect x="92" y="350" width="118" height="168" rx="56" fill="url(#coque)"/>
<rect x="390" y="350" width="118" height="168" rx="56" fill="url(#coque)"/>
<rect x="190" y="366" width="34" height="136" rx="17" fill="#1b1e22"/>
<rect x="376" y="366" width="34" height="136" rx="17" fill="#1b1e22"/>
<ellipse cx="135" cy="400" rx="22" ry="34" fill="#ffffff" opacity=".08"/>
<ellipse cx="433" cy="400" rx="22" ry="34" fill="#ffffff" opacity=".08"/>
<circle cx="168" cy="482" r="5" fill="#9aa3ad"/>"""),

    # Smartphone noir : dos (appareil photo) et face (écran)
    "iphone": _svg("""
<linearGradient id="dos" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#3a3f47"/><stop offset="1" stop-color="#14171b"/></linearGradient>
<linearGradient id="ecran" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#1e3a8a"/><stop offset=".55" stop-color="#7c3aed"/><stop offset="1" stop-color="#f472b6"/></linearGradient>
<radialGradient id="lentille" cx="40%" cy="35%" r="70%"><stop offset="0" stop-color="#5b7cfa"/><stop offset=".35" stop-color="#111827"/><stop offset="1" stop-color="#000"/></radialGradient>""", 170, """
<rect x="128" y="96" width="210" height="420" rx="40" fill="#1a1d22"/>
<rect x="139" y="107" width="188" height="398" rx="32" fill="url(#ecran)"/>
<rect x="203" y="121" width="60" height="18" rx="9" fill="#050608"/>
<text x="233" y="250" text-anchor="middle" font-family="Segoe UI, Arial" font-size="56" font-weight="300" fill="#ffffff">9:41</text>
<rect x="262" y="76" width="210" height="440" rx="42" fill="url(#dos)"/>
<rect x="262" y="76" width="210" height="440" rx="42" fill="none" stroke="#5a616b" stroke-width="3"/>
<rect x="282" y="96" width="98" height="98" rx="26" fill="#2b3037" stroke="#4b525c" stroke-width="2"/>
<circle cx="309" cy="123" r="19" fill="#1f242a"/><circle cx="309" cy="123" r="14" fill="url(#lentille)"/>
<circle cx="353" cy="167" r="19" fill="#1f242a"/><circle cx="353" cy="167" r="14" fill="url(#lentille)"/>
<circle cx="355" cy="121" r="7" fill="#fef3c7" opacity=".85"/>
<rect x="470" y="190" width="6" height="64" rx="3" fill="#2b3037"/>"""),

    # Tablette grise avec stylet
    "tablette": _svg("""
<linearGradient id="cadre" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#a3abb6"/><stop offset="1" stop-color="#5f6772"/></linearGradient>
<linearGradient id="ecran" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#0ea5e9"/><stop offset=".6" stop-color="#6366f1"/><stop offset="1" stop-color="#a855f7"/></linearGradient>""", 230, """
<rect x="70" y="140" width="460" height="320" rx="30" fill="url(#cadre)"/>
<rect x="86" y="156" width="428" height="288" rx="18" fill="#0b1020"/>
<rect x="92" y="162" width="416" height="276" rx="14" fill="url(#ecran)"/>
<path d="M92 360 C180 300 260 390 360 330 C430 290 480 320 508 300 L508 424 Q508 438 494 438 L106 438 Q92 438 92 424 Z" fill="#ffffff" opacity=".18"/>
<path d="M92 400 C200 350 300 420 508 360 L508 424 Q508 438 494 438 L106 438 Q92 438 92 424 Z" fill="#ffffff" opacity=".14"/>
<circle cx="300" cy="149" r="4" fill="#2b3037"/>
<rect x="150" y="486" width="300" height="12" rx="6" fill="#6b7280" transform="rotate(-4 300 492)"/>
<polygon points="146,494 132,499 148,503" fill="#374151" transform="rotate(-4 300 492)"/>"""),

    # Console portable blanche
    "console": _svg("""
<linearGradient id="manette" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset="1" stop-color="#dfe3e8"/></linearGradient>
<linearGradient id="ciel" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#38bdf8"/><stop offset="1" stop-color="#e0f2fe"/></linearGradient>""", 250, """
<path d="M150 190 L118 190 Q60 190 60 250 L60 350 Q60 410 118 410 L150 410 Z" fill="url(#manette)" stroke="#cfd5dc" stroke-width="3"/>
<path d="M450 190 L482 190 Q540 190 540 250 L540 350 Q540 410 482 410 L450 410 Z" fill="url(#manette)" stroke="#cfd5dc" stroke-width="3"/>
<rect x="150" y="190" width="300" height="220" rx="10" fill="#22262c"/>
<rect x="166" y="204" width="268" height="192" rx="6" fill="url(#ciel)"/>
<circle cx="380" cy="250" r="20" fill="#fde047"/>
<path d="M166 352 C220 300 270 330 310 312 C350 296 392 318 434 300 L434 396 L166 396 Z" fill="#4ade80"/>
<path d="M166 372 C240 340 320 372 434 344 L434 396 L166 396 Z" fill="#16a34a"/>
<rect x="222" y="322" width="22" height="30" rx="4" fill="#ef4444"/><circle cx="233" cy="316" r="10" fill="#fca5a5"/>
<circle cx="104" cy="240" r="20" fill="#2f343b"/><circle cx="104" cy="240" r="12" fill="#454b53"/>
<circle cx="104" cy="306" r="9" fill="#2f343b"/><circle cx="84" cy="326" r="9" fill="#2f343b"/><circle cx="124" cy="326" r="9" fill="#2f343b"/><circle cx="104" cy="346" r="9" fill="#2f343b"/>
<circle cx="496" cy="250" r="9" fill="#2f343b"/><circle cx="476" cy="270" r="9" fill="#2f343b"/><circle cx="516" cy="270" r="9" fill="#2f343b"/><circle cx="496" cy="290" r="9" fill="#2f343b"/>
<circle cx="496" cy="350" r="20" fill="#2f343b"/><circle cx="496" cy="350" r="12" fill="#454b53"/>"""),

    # Aspirateur balai sans fil
    "dyson": _svg("""
<linearGradient id="or" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#f5c542"/><stop offset=".5" stop-color="#d9a21b"/><stop offset="1" stop-color="#a87b0c"/></linearGradient>
<linearGradient id="nickel" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#d1d5db"/><stop offset=".5" stop-color="#9ca3af"/><stop offset="1" stop-color="#6b7280"/></linearGradient>
<linearGradient id="bac" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#e2e8f0" stop-opacity=".9"/><stop offset="1" stop-color="#94a3b8" stop-opacity=".9"/></linearGradient>""", 150, """
<path d="M330 70 Q392 70 392 130 L392 200 Q392 214 378 214 L364 214 L364 132 Q364 100 332 100 Z" fill="#7c3aed"/>
<rect x="300" y="84" width="54" height="150" rx="22" fill="url(#nickel)"/>
<rect x="246" y="150" width="70" height="132" rx="24" fill="url(#bac)" stroke="#94a3b8" stroke-width="2"/>
<path d="M258 180 H304 M258 206 H304 M258 232 H304" stroke="#64748b" stroke-width="3" opacity=".5"/>
<rect x="296" y="100" width="62" height="60" rx="16" fill="url(#or)"/>
<circle cx="327" cy="130" r="13" fill="#1f2937"/><circle cx="327" cy="130" r="7" fill="#22d3ee"/>
<rect x="274" y="278" width="26" height="196" rx="9" fill="#dc2626"/>
<rect x="279" y="282" width="6" height="188" rx="3" fill="#fca5a5" opacity=".6"/>
<rect x="198" y="468" width="190" height="50" rx="18" fill="#374151"/>
<rect x="208" y="476" width="170" height="10" rx="5" fill="#4b5563"/>
<polygon points="198,504 110,520 110,540 198,516" fill="#22c55e" opacity=".35"/>
<circle cx="200" cy="510" r="5" fill="#4ade80"/>"""),

    # Souris ergonomique graphite
    "souris": _svg("""
<linearGradient id="corps" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#6b7280"/><stop offset="1" stop-color="#1f2937"/></linearGradient>
<linearGradient id="reflet" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffffff" stop-opacity=".25"/><stop offset="1" stop-color="#ffffff" stop-opacity="0"/></linearGradient>""", 170, """
<path d="M300 78 C396 78 438 168 438 270 C438 400 384 502 296 502 C206 502 162 420 162 318 C162 196 196 78 300 78 Z" fill="url(#corps)"/>
<path d="M300 78 C396 78 438 168 438 270 L300 250 Z" fill="#ffffff" opacity=".05"/>
<path d="M300 92 L300 248" stroke="#111827" stroke-width="4"/>
<path d="M176 240 C230 262 370 262 426 236" fill="none" stroke="#111827" stroke-width="3" opacity=".6"/>
<rect x="286" y="128" width="28" height="66" rx="14" fill="#9ca3af"/>
<path d="M290 140 H310 M290 152 H310 M290 164 H310 M290 176 H310" stroke="#4b5563" stroke-width="3"/>
<rect x="166" y="300" width="20" height="44" rx="8" fill="#374151"/>
<rect x="168" y="352" width="20" height="44" rx="8" fill="#374151"/>
<path d="M210 120 C250 96 300 92 330 96 C280 104 240 128 220 170 Z" fill="url(#reflet)"/>
<circle cx="300" cy="430" r="6" fill="#9ca3af"/>"""),
}
