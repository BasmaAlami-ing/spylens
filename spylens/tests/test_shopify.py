import pytest

from spylens.parsers.shopify import (
    ShopifyExtractor,
    detect_shopify_currency,
    looks_like_shopify,
    parse_products_json,
)

PRODUCT = {
    "title": " Air Run ",
    "handle": "air-run",
    "vendor": "RunCo",
    "images": [{"src": "https://cdn.shopify.com/air-run.jpg"}],
    "variants": [
        {"title": "42", "price": "80.00", "sku": "AR-42", "available": False},
        {"title": "43", "price": "75.50", "sku": "AR-43", "available": True},
    ],
}


class FakeFetcher:
    def __init__(self, pages):
        self.pages = pages
        self.calls = []

    def get_json(self, url):
        self.calls.append(url)
        return self.pages[url]


def test_parse_products_json():
    products = parse_products_json({"products": [PRODUCT]}, "https://shop.com/collections/all", "EUR")
    assert len(products) == 1
    p = products[0]
    assert p.title == "Air Run"
    assert p.url == "https://shop.com/products/air-run"
    assert p.price == 75.5  # prix le plus bas parmi les variantes
    assert p.currency == "EUR"
    assert p.in_stock is True  # au moins une variante disponible
    assert p.image == "https://cdn.shopify.com/air-run.jpg"
    assert p.vendor == "RunCo"
    assert p.sku == "AR-42"
    assert len(p.variants) == 2
    assert p.validate() == []


def test_all_variants_unavailable():
    data = {**PRODUCT, "variants": [{"title": "S", "price": "10.00", "available": False}]}
    p = parse_products_json({"products": [data]}, "https://shop.com")[0]
    assert p.in_stock is False


def test_fetch_product_uses_json_endpoint():
    fetcher = FakeFetcher({"https://shop.com/products/air-run.json": {"product": PRODUCT}})
    products = ShopifyExtractor(fetcher).fetch_product(
        "https://shop.com/collections/men/products/air-run?variant=1", "EUR"
    )
    assert products[0].title == "Air Run"
    assert fetcher.calls == ["https://shop.com/products/air-run.json"]


def test_fetch_product_rejects_non_product_url():
    with pytest.raises(ValueError):
        ShopifyExtractor(FakeFetcher({})).fetch_product("https://shop.com/collections/all")


def test_fetch_store_paginates_and_stops():
    page1 = {"products": [{**PRODUCT, "handle": f"p{i}"} for i in range(2)]}
    page2 = {"products": [{**PRODUCT, "handle": "p2"}]}
    fetcher = FakeFetcher(
        {
            "https://shop.com/products.json?limit=2&page=1": page1,
            "https://shop.com/products.json?limit=2&page=2": page2,
        }
    )
    products = ShopifyExtractor(fetcher).fetch_store("https://shop.com/anything", page_size=2)
    assert [p.url.rsplit("/", 1)[1] for p in products] == ["p0", "p1", "p2"]
    assert len(fetcher.calls) == 2  # page 2 incomplète : on s'arrête


def test_fetch_store_respects_limit():
    page1 = {"products": [{**PRODUCT, "handle": f"p{i}"} for i in range(2)]}
    fetcher = FakeFetcher({"https://shop.com/products.json?limit=2&page=1": page1})
    products = ShopifyExtractor(fetcher).fetch_store("https://shop.com", limit=1, page_size=2)
    assert len(products) == 1
    assert len(fetcher.calls) == 1


def test_detection_helpers():
    assert looks_like_shopify('<script src="https://cdn.shopify.com/s/x.js"></script>')
    assert not looks_like_shopify("<html><body>Hello</body></html>")
    assert detect_shopify_currency('<script>Shopify.currency = {"active":"MAD","rate":"1.0"};</script>') == "MAD"
    assert detect_shopify_currency('<meta property="og:price:currency" content="eur">') == "EUR"
    assert detect_shopify_currency("<html></html>") is None
