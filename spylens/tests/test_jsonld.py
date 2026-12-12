import json

from spylens.parsers.jsonld import JsonLdParser

URL = "https://shop.com/p/chaise"


def page(*blocks):
    scripts = "".join(
        f'<script type="application/ld+json">{json.dumps(b)}</script>' for b in blocks
    )
    return f"<html><head>{scripts}</head><body></body></html>"


def test_simple_product():
    html = page(
        {
            "@context": "https://schema.org",
            "@type": "Product",
            "name": "Chaise",
            "image": ["https://shop.com/c.jpg", "https://shop.com/d.jpg"],
            "brand": {"@type": "Brand", "name": "Maison"},
            "sku": "CH-1",
            "offers": {
                "@type": "Offer",
                "price": "129.90",
                "priceCurrency": "EUR",
                "availability": "https://schema.org/InStock",
            },
        }
    )
    p = JsonLdParser().parse(html, URL)[0]
    assert (p.title, p.price, p.currency, p.in_stock) == ("Chaise", 129.9, "EUR", True)
    assert p.image == "https://shop.com/c.jpg"
    assert p.vendor == "Maison"
    assert p.sku == "CH-1"
    assert p.url == URL


def test_graph_and_out_of_stock():
    html = page(
        {
            "@graph": [
                {"@type": "WebSite", "name": "Shop"},
                {
                    "@type": ["Product", "Thing"],
                    "name": "Table",
                    "offers": {"price": 300, "priceCurrency": "USD", "availability": "http://schema.org/OutOfStock"},
                },
            ]
        }
    )
    products = JsonLdParser().parse(html, URL)
    assert len(products) == 1
    assert products[0].price == 300.0
    assert products[0].in_stock is False


def test_aggregate_offer_and_offer_list():
    agg = page({"@type": "Product", "name": "A", "offers": {"@type": "AggregateOffer", "lowPrice": "10", "priceCurrency": "EUR"}})
    assert JsonLdParser().parse(agg, URL)[0].price == 10.0
    many = page({"@type": "Product", "name": "B", "offers": [{"price": "20"}, {"price": "15"}]})
    assert JsonLdParser().parse(many, URL)[0].price == 15.0


def test_product_group_with_variants():
    html = page(
        {
            "@type": "ProductGroup",
            "name": "T-shirt",
            "hasVariant": [
                {"@type": "Product", "name": "S", "sku": "S1", "offers": {"price": "20", "availability": "InStock"}},
                {"@type": "Product", "name": "M", "sku": "M1", "offers": {"price": "18", "availability": "OutOfStock"}},
            ],
        }
    )
    p = JsonLdParser().parse(html, URL)[0]
    assert p.price == 18.0
    assert p.in_stock is True
    assert len(p.variants) == 2


def test_ignores_invalid_json_and_non_products():
    html = (
        '<script type="application/ld+json">{ceci n\'est pas du json</script>'
        + page({"@type": "Organization", "name": "X"})
    )
    assert JsonLdParser().parse(html, URL) == []
