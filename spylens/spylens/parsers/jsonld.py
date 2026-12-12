"""Niveau 2 : données structurées schema.org (JSON-LD) présentes dans la page."""

from __future__ import annotations

import json
from typing import Any, Iterator, Optional

from bs4 import BeautifulSoup

from ..models import Product, Variant
from ..utils import parse_price

_IN_STOCK = {"InStock", "LimitedAvailability", "OnlineOnly", "InStoreOnly", "PreOrder", "BackOrder"}
_OUT_OF_STOCK = {"OutOfStock", "SoldOut", "Discontinued"}


def _nodes(data: Any) -> Iterator[dict]:
    """Parcourt un document JSON-LD (dict, liste ou @graph) et renvoie tous les dicts."""
    if isinstance(data, list):
        for item in data:
            yield from _nodes(item)
    elif isinstance(data, dict):
        yield data
        graph = data.get("@graph")
        if graph:
            yield from _nodes(graph)


def _has_type(node: dict, wanted: str) -> bool:
    kind = node.get("@type")
    kinds = kind if isinstance(kind, list) else [kind]
    return wanted in kinds


def _availability(value: Any) -> Optional[bool]:
    if not isinstance(value, str):
        return None
    name = value.rsplit("/", 1)[-1]
    if name in _IN_STOCK:
        return True
    if name in _OUT_OF_STOCK:
        return False
    return None


def _image(value: Any) -> Optional[str]:
    if isinstance(value, list):
        return _image(value[0]) if value else None
    if isinstance(value, dict):
        return value.get("url") or value.get("contentUrl")
    return value if isinstance(value, str) else None


def _name(value: Any) -> Optional[str]:
    if isinstance(value, dict):
        return value.get("name")
    return value if isinstance(value, str) else None


def _offer_info(offers: Any) -> tuple[Optional[float], Optional[str], Optional[bool]]:
    """Retourne (prix, devise, en_stock) à partir du champ « offers »."""
    items = offers if isinstance(offers, list) else [offers]
    prices: list[float] = []
    currency: Optional[str] = None
    flags: list[bool] = []
    for offer in items:
        if not isinstance(offer, dict):
            continue
        raw = offer.get("price")
        if raw is None:
            raw = offer.get("lowPrice")
        if raw is None and isinstance(offer.get("priceSpecification"), dict):
            raw = offer["priceSpecification"].get("price")
        price, text_currency = parse_price(raw)
        if price is not None:
            prices.append(price)
        currency = currency or offer.get("priceCurrency") or text_currency
        flag = _availability(offer.get("availability"))
        if flag is not None:
            flags.append(flag)
    return (min(prices) if prices else None), currency, (any(flags) if flags else None)


class JsonLdParser:
    name = "jsonld"

    def parse(self, html: str, url: str) -> list[Product]:
        soup = BeautifulSoup(html, "html.parser")
        products: list[Product] = []
        for script in soup.find_all("script", attrs={"type": "application/ld+json"}):
            raw = script.string or script.get_text()
            try:
                data = json.loads(raw)
            except ValueError:
                continue
            for node in _nodes(data):
                if _has_type(node, "Product") or _has_type(node, "ProductGroup"):
                    product = self._to_product(node, url)
                    if product:
                        products.append(product)
        return products

    def _to_product(self, node: dict, url: str) -> Optional[Product]:
        title = (node.get("name") or "").strip()
        if not title:
            return None
        price, currency, in_stock = _offer_info(node.get("offers"))

        variants: list[Variant] = []
        for child in node.get("hasVariant") or []:
            if not isinstance(child, dict):
                continue
            v_price, v_currency, v_stock = _offer_info(child.get("offers"))
            currency = currency or v_currency
            variants.append(
                Variant(title=child.get("name") or "", price=v_price, sku=child.get("sku"), in_stock=v_stock)
            )
        if price is None and variants:
            prices = [v.price for v in variants if v.price is not None]
            price = min(prices) if prices else None
        if in_stock is None and variants:
            flags = [v.in_stock for v in variants if v.in_stock is not None]
            in_stock = any(flags) if flags else None

        return Product(
            url=node.get("url") if isinstance(node.get("url"), str) else url,
            title=title,
            price=price,
            currency=currency,
            in_stock=in_stock,
            image=_image(node.get("image")),
            vendor=_name(node.get("brand")),
            sku=str(node["sku"]) if node.get("sku") else None,
            variants=variants,
            source=self.name,
        )
