"""Tests de l'API FastAPI — utilise un TestClient sans réseau réel."""
from __future__ import annotations

from unittest.mock import patch

import pytest
from fastapi.testclient import TestClient

from spylens.api import app
from spylens.models import Product, Variant
from spylens.pipeline import ExtractionResult

client = TestClient(app)

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------
def _ok_result(url: str = "https://shop.com/products/air-run") -> ExtractionResult:
    p = Product(
        url=url,
        title="Air Run",
        price=75.5,
        currency="EUR",
        in_stock=True,
        image="https://cdn.shopify.com/air-run.jpg",
        vendor="RunCo",
        sku="AR-42",
        variants=[Variant(title="42", price=75.5, sku="AR-42", in_stock=True)],
        source="shopify",
    )
    result = ExtractionResult(url=url, products=[p], parser="shopify")
    return result


def _fail_result(url: str, errors: list[str]) -> ExtractionResult:
    return ExtractionResult(url=url, errors=errors)


# ---------------------------------------------------------------------------
# /health
# ---------------------------------------------------------------------------
def test_health():
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json() == {"status": "ok"}


# ---------------------------------------------------------------------------
# POST /extract/product
# ---------------------------------------------------------------------------
def test_extract_product_ok():
    url = "https://shop.com/products/air-run"
    with patch("spylens.api._extractor.extract_product", return_value=_ok_result(url)):
        resp = client.post("/extract/product", json={"url": url})
    assert resp.status_code == 200
    data = resp.json()
    assert data["title"] == "Air Run"
    assert data["price"] == 75.5
    assert data["currency"] == "EUR"
    assert data["source"] == "shopify"
    assert len(data["variants"]) == 1


def test_extract_product_not_found():
    url = "https://shop.com/products/unknown"
    with patch(
        "spylens.api._extractor.extract_product",
        return_value=_fail_result(url, ["jsonld: aucun produit valide", "generic: aucun produit valide"]),
    ):
        resp = client.post("/extract/product", json={"url": url})
    assert resp.status_code == 404
    assert "errors" in resp.json()["detail"]


def test_extract_product_fetch_error():
    url = "https://shop.com/products/broken"
    with patch(
        "spylens.api._extractor.extract_product",
        return_value=_fail_result(url, ["fetch: HTTP 403 pour https://shop.com/products/broken"]),
    ):
        resp = client.post("/extract/product", json={"url": url})
    assert resp.status_code == 502


def test_extract_product_invalid_url():
    resp = client.post("/extract/product", json={"url": "pas-une-url"})
    assert resp.status_code == 422


# ---------------------------------------------------------------------------
# POST /extract/store
# ---------------------------------------------------------------------------
def test_extract_store_ok():
    url = "https://shop.com"
    result = ExtractionResult(
        url=url,
        products=[_ok_result(f"{url}/products/p{i}").products[0] for i in range(3)],
        parser="shopify",
    )
    with patch("spylens.api._extractor.extract_store", return_value=result):
        resp = client.post("/extract/store", json={"url": url})
    assert resp.status_code == 200
    assert len(resp.json()) == 3


def test_extract_store_not_found():
    url = "https://not-shopify.com"
    with patch(
        "spylens.api._extractor.extract_store",
        return_value=_fail_result(url, ["shopify: Not Found (l'extraction de catalogue ne gère que les boutiques Shopify)"]),
    ):
        resp = client.post("/extract/store", json={"url": url})
    assert resp.status_code == 404


def test_extract_store_with_limit():
    url = "https://shop.com"
    result = ExtractionResult(
        url=url,
        products=[_ok_result(f"{url}/products/p{i}").products[0] for i in range(2)],
        parser="shopify",
    )
    with patch("spylens.api._extractor.extract_store", return_value=result) as mock:
        resp = client.post("/extract/store", json={"url": url, "limit": 2})
    assert resp.status_code == 200
    # Pydantic normalise https://shop.com → https://shop.com/
    called_url, called_limit = mock.call_args.args[0], mock.call_args.kwargs["limit"]
    assert called_url in (url, url + "/")
    assert called_limit == 2
