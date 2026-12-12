"""Le pipeline : URL -> téléchargement -> parseur -> validation -> produits propres.

Ordre d'essai (du plus fiable au moins fiable) :
  custom (votre config) -> shopify -> jsonld -> generic (heuristiques)
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Callable, Optional

from .fetcher import FetchError, Fetcher
from .models import Product
from .utils import origin_of
from .parsers.generic import GenericParser, SiteConfig, config_for
from .parsers.jsonld import JsonLdParser
from .parsers.shopify import (
    ShopifyExtractor,
    detect_shopify_currency,
    is_product_url,
    looks_like_shopify,
)


@dataclass
class ExtractionResult:
    url: str
    products: list[Product] = field(default_factory=list)
    parser: Optional[str] = None
    errors: list[str] = field(default_factory=list)

    @property
    def ok(self) -> bool:
        return bool(self.products)

    def to_dict(self) -> dict:
        return {
            "url": self.url,
            "parser": self.parser,
            "errors": self.errors,
            "products": [p.to_dict() for p in self.products],
        }


class Extractor:
    def __init__(self, fetcher=None, site_configs: Optional[dict[str, SiteConfig]] = None) -> None:
        self.fetcher = fetcher or Fetcher()
        self.site_configs = site_configs or {}
        self.shopify = ShopifyExtractor(self.fetcher)

    def extract_product(self, url: str) -> ExtractionResult:
        """Extrait un produit à partir de l'URL de sa page."""
        result = ExtractionResult(url=url)
        try:
            html = self.fetcher.get_text(url)
        except FetchError as exc:
            result.errors.append(f"fetch: {exc}")
            return result

        attempts: list[tuple[str, Callable[[], list[Product]]]] = []
        config = config_for(url, self.site_configs)
        if config:
            attempts.append(("custom", lambda: GenericParser(config).parse(html, url)))
        if looks_like_shopify(html) and is_product_url(url):
            attempts.append(
                ("shopify", lambda: self.shopify.fetch_product(url, detect_shopify_currency(html)))
            )
        attempts.append(("jsonld", lambda: JsonLdParser().parse(html, url)))
        attempts.append(("generic", lambda: GenericParser().parse(html, url)))

        for name, attempt in attempts:
            try:
                products = [p for p in attempt() if not p.validate()]
            except Exception as exc:  # un parseur qui plante ne doit pas bloquer les suivants
                result.errors.append(f"{name}: {exc}")
                continue
            if products:
                for product in products:
                    product.source = name
                result.products = products
                result.parser = name
                return result
            result.errors.append(f"{name}: aucun produit valide")
        return result

    def extract_store(self, url: str, limit: Optional[int] = None, max_pages: int = 10) -> ExtractionResult:
        """Extrait le catalogue d'une boutique (Shopify uniquement pour l'instant)."""
        result = ExtractionResult(url=url)
        try:
            currency = None
            try:
                currency = detect_shopify_currency(self.fetcher.get_text(origin_of(url)))
            except FetchError:
                pass  # la devise est optionnelle
            products = self.shopify.fetch_store(url, limit=limit, max_pages=max_pages, currency=currency)
        except (FetchError, ValueError, KeyError, TypeError, AttributeError) as exc:
            result.errors.append(
                f"shopify: {exc} (l'extraction de catalogue ne gère que les boutiques Shopify)"
            )
            return result
        result.products = [p for p in products if not p.validate()]
        result.parser = "shopify"
        if not result.products:
            result.errors.append("shopify: aucun produit valide")
        return result
