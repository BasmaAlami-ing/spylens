import json

from spylens.fetcher import FetchError
from spylens.parsers.generic import SiteConfig
from spylens.pipeline import Extractor


class FakeFetcher:
    def __init__(self, pages):
        self.pages = pages

    def _lookup(self, url):
        if url not in self.pages:
            raise FetchError(f"HTTP 404 pour {url}")
        return self.pages[url]

    def get_text(self, url):
        value = self._lookup(url)
        return value if isinstance(value, str) else json.dumps(value)

    def get_json(self, url):
        value = self._lookup(url)
        return json.loads(value) if isinstance(value, str) else value


SHOPIFY_PAGE = (
    '<html><head><script src="https://cdn.shopify.com/x.js"></script>'
    '<script>Shopify.currency = {"active":"EUR","rate":"1.0"};</script></head><body></body></html>'
)
SHOPIFY_PRODUCT = {
    "product": {
        "title": "Air Run",
        "handle": "air-run",
        "variants": [{"title": "42", "price": "80.00", "available": True}],
    }
}
JSONLD_PAGE = (
    '<html><head><script type="application/ld+json">'
    '{"@type":"Product","name":"Chaise","offers":{"price":"129.90","priceCurrency":"EUR"}}'
    "</script></head></html>"
)
META_PAGE = (
    '<html><head><meta property="og:title" content="Lampe">'
    '<meta property="product:price:amount" content="59.90"></head></html>'
)


def test_shopify_is_tried_first():
    url = "https://shop.com/products/air-run"
    fetcher = FakeFetcher({url: SHOPIFY_PAGE, "https://shop.com/products/air-run.json": SHOPIFY_PRODUCT})
    result = Extractor(fetcher).extract_product(url)
    assert result.ok and result.parser == "shopify"
    assert result.products[0].price == 80.0
    assert result.products[0].currency == "EUR"
    assert result.products[0].source == "shopify"


def test_falls_back_to_jsonld_when_shopify_endpoint_fails():
    url = "https://shop.com/products/air-run"
    fetcher = FakeFetcher({url: SHOPIFY_PAGE + JSONLD_PAGE})  # pas de .json -> erreur 404
    result = Extractor(fetcher).extract_product(url)
    assert result.parser == "jsonld"
    assert any(e.startswith("shopify:") for e in result.errors)


def test_jsonld_then_generic():
    fetcher = FakeFetcher({"https://a.com/1": JSONLD_PAGE, "https://b.com/2": META_PAGE})
    extractor = Extractor(fetcher)
    assert extractor.extract_product("https://a.com/1").parser == "jsonld"
    result = extractor.extract_product("https://b.com/2")
    assert result.parser == "generic"
    assert result.products[0].price == 59.9


def test_custom_config_has_priority():
    html = JSONLD_PAGE + '<h1 id="t">Titre perso</h1><span id="p">10 €</span>'
    fetcher = FakeFetcher({"https://a.com/1": html})
    configs = {"a.com": SiteConfig(title="#t", price="#p")}
    result = Extractor(fetcher, site_configs=configs).extract_product("https://a.com/1")
    assert result.parser == "custom"
    assert result.products[0].title == "Titre perso"
    assert result.products[0].source == "custom"


def test_failure_collects_errors():
    fetcher = FakeFetcher({"https://a.com/1": "<html><body>rien d'utile</body></html>"})
    result = Extractor(fetcher).extract_product("https://a.com/1")
    assert not result.ok
    assert len(result.errors) == 2  # jsonld + generic

    missing = Extractor(FakeFetcher({})).extract_product("https://a.com/404")
    assert not missing.ok and missing.errors[0].startswith("fetch:")


def test_invalid_products_are_filtered_out():
    page = (
        '<script type="application/ld+json">{"@type":"Product","name":"Sans prix"}</script>'
    )
    result = Extractor(FakeFetcher({"https://a.com/1": page})).extract_product("https://a.com/1")
    assert not result.ok


def test_extract_store():
    products = {"products": [{"title": f"P{i}", "handle": f"p{i}", "variants": [{"price": "5.00"}]} for i in range(3)]}
    fetcher = FakeFetcher(
        {
            "https://shop.com": SHOPIFY_PAGE,
            "https://shop.com/products.json?limit=250&page=1": products,
        }
    )
    result = Extractor(fetcher).extract_store("https://shop.com/collections/all", limit=2)
    assert result.ok and len(result.products) == 2
    assert result.products[0].currency == "EUR"


def test_extract_store_on_non_shopify_site_reports_error():
    result = Extractor(FakeFetcher({"https://a.com": "<html></html>"})).extract_store("https://a.com")
    assert not result.ok
    assert "Shopify" in result.errors[0]
