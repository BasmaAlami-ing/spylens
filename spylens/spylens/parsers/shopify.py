"""Niveau 1 : boutiques Shopify, via les fichiers JSON publics (/products.json)."""

from __future__ import annotations

import re
from typing import Optional
from urllib.parse import urlparse

from bs4 import BeautifulSoup

from ..models import Product, Variant
from ..utils import origin_of

_HANDLE = re.compile(r"/products/([^/?#]+)")
_MARKERS = ("cdn.shopify.com", "Shopify.theme", "shopify-digital-wallet", "myshopify.com")
_CURRENCY_JS = re.compile(r'Shopify\.currency\s*=\s*\{[^}]*"active"\s*:\s*"([A-Z]{3})"')


def looks_like_shopify(html: str) -> bool:
    return any(marker in html for marker in _MARKERS)


def is_product_url(url: str) -> bool:
    return bool(_HANDLE.search(urlparse(url).path))


def detect_shopify_currency(html: str) -> Optional[str]:
    match = _CURRENCY_JS.search(html)
    if match:
        return match.group(1)
    soup = BeautifulSoup(html, "html.parser")
    tag = soup.find("meta", attrs={"property": "og:price:currency"}) or soup.find(
        "meta", attrs={"itemprop": "priceCurrency"}
    )
    if tag and tag.get("content"):
        return tag["content"].strip().upper()
    return None


def _to_float(value) -> Optional[float]:
    try:
        return round(float(value), 2)
    except (TypeError, ValueError):
        return None


def product_from_dict(data: dict, base_url: str, currency: Optional[str] = None) -> Product:
    handle = data.get("handle")
    url = f"{origin_of(base_url)}/products/{handle}" if handle else base_url

    variants = [
        Variant(
            title=v.get("title") or "",
            price=_to_float(v.get("price")),
            sku=v.get("sku") or None,
            in_stock=v.get("available"),
        )
        for v in data.get("variants") or []
    ]
    prices = [v.price for v in variants if v.price is not None]
    stock_flags = [v.in_stock for v in variants if v.in_stock is not None]

    image = None
    images = data.get("images") or []
    if images and isinstance(images[0], dict):
        image = images[0].get("src")
    elif isinstance(data.get("image"), dict):
        image = data["image"].get("src")

    return Product(
        url=url,
        title=(data.get("title") or "").strip(),
        price=min(prices) if prices else None,
        currency=currency,
        in_stock=any(stock_flags) if stock_flags else None,
        image=image,
        vendor=data.get("vendor") or None,
        sku=next((v.sku for v in variants if v.sku), None),
        variants=variants,
        source="shopify",
    )


def parse_products_json(payload: dict, base_url: str, currency: Optional[str] = None) -> list[Product]:
    return [product_from_dict(p, base_url, currency) for p in payload.get("products") or []]


class ShopifyExtractor:
    """Récupère les produits d'une boutique Shopify (un produit ou toute la boutique)."""

    def __init__(self, fetcher) -> None:
        self.fetcher = fetcher

    def fetch_product(self, url: str, currency: Optional[str] = None) -> list[Product]:
        match = _HANDLE.search(urlparse(url).path)
        if not match:
            raise ValueError("Pas une URL de produit Shopify (/products/<nom>)")
        data = self.fetcher.get_json(f"{origin_of(url)}/products/{match.group(1)}.json")
        if not isinstance(data, dict) or "product" not in data:
            raise ValueError("Réponse Shopify inattendue")
        return [product_from_dict(data["product"], url, currency)]

    def fetch_store(
        self,
        url: str,
        limit: Optional[int] = None,
        max_pages: int = 10,
        page_size: int = 250,
        currency: Optional[str] = None,
    ) -> list[Product]:
        base = origin_of(url)
        products: list[Product] = []
        for page in range(1, max_pages + 1):
            payload = self.fetcher.get_json(f"{base}/products.json?limit={page_size}&page={page}")
            batch = parse_products_json(payload, base, currency)
            products.extend(batch)
            if limit is not None and len(products) >= limit:
                return products[:limit]
            if len(batch) < page_size:
                break
        return products
