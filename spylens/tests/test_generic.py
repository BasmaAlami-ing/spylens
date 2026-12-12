import pytest

from spylens.parsers.generic import GenericParser, SiteConfig, load_site_configs

URL = "https://boutique.ma/produit/1"

CUSTOM_HTML = """
<html><body>
  <h1 class="product-title"> Tajine en terre </h1>
  <span class="old-price">500 DH</span>
  <span class="current-price">349,00 DH</span>
  <img class="main-photo" src="https://boutique.ma/tajine.jpg">
  <p class="stock-status">Rupture de stock</p>
</body></html>
"""

HEURISTIC_HTML = """
<html><head>
  <title>Titre de la page</title>
  <meta property="og:title" content="Lampe design">
  <meta property="og:image" content="https://boutique.ma/lampe.jpg">
  <meta property="product:price:amount" content="59.90">
  <meta property="product:price:currency" content="EUR">
  <meta property="product:availability" content="in stock">
</head><body></body></html>
"""


def test_custom_config():
    cfg = SiteConfig(
        title="h1.product-title",
        price="span.current-price",
        image="img.main-photo@src",
        availability="p.stock-status",
        default_currency="MAD",
    )
    p = GenericParser(cfg).parse(CUSTOM_HTML, URL)[0]
    assert p.title == "Tajine en terre"
    assert p.price == 349.0  # pas l'ancien prix
    assert p.currency == "MAD"
    assert p.image == "https://boutique.ma/tajine.jpg"
    assert p.in_stock is False
    assert p.source == "custom"


def test_heuristics_with_meta_tags():
    p = GenericParser().parse(HEURISTIC_HTML, URL)[0]
    assert (p.title, p.price, p.currency, p.in_stock) == ("Lampe design", 59.9, "EUR", True)
    assert p.image == "https://boutique.ma/lampe.jpg"


def test_heuristics_with_price_class_skips_old_price():
    html = (
        "<html><body><h1>Vase</h1>"
        '<span class="price-old">99 €</span><span class="product-price">49,90 €</span></body></html>'
    )
    p = GenericParser().parse(html, URL)[0]
    assert (p.price, p.currency) == (49.9, "EUR")


def test_itemprop_price():
    html = '<html><body><h1>Sac</h1><span itemprop="price" content="25.00"></span><meta itemprop="priceCurrency" content="USD"></body></html>'
    p = GenericParser().parse(html, URL)[0]
    assert (p.price, p.currency) == (25.0, "USD")


def test_returns_nothing_without_price_or_title():
    assert GenericParser().parse("<html><body><h1>Seulement un titre</h1></body></html>", URL) == []
    assert GenericParser(SiteConfig(title="h1", price="span.nope")).parse(CUSTOM_HTML, URL) == []


def test_load_site_configs(tmp_path):
    path = tmp_path / "sites.yaml"
    path.write_text(
        'www.Boutique.ma:\n  title: "h1"\n  price: ".p"\n  default_currency: "MAD"\n', encoding="utf-8"
    )
    configs = load_site_configs(path)
    assert set(configs) == {"boutique.ma"}
    assert configs["boutique.ma"].default_currency == "MAD"


def test_load_site_configs_rejects_unknown_keys(tmp_path):
    path = tmp_path / "sites.yaml"
    path.write_text("boutique.ma:\n  prix: '.p'\n", encoding="utf-8")
    with pytest.raises(ValueError):
        load_site_configs(path)
