"""Niveau 3 : lecture directe de la page avec des sélecteurs CSS.

Deux modes :
- avec une configuration par site (sites.yaml) : on suit exactement vos sélecteurs ;
- sans configuration : on tente des heuristiques (balises Open Graph, itemprop, classes « price »).

Syntaxe d'un sélecteur : "css" ou "css@attribut" (ex. "img.main@src").
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path
from typing import Optional

import yaml
from bs4 import BeautifulSoup, Tag

from ..models import Product
from ..utils import domain_of, parse_price

_SKIP_PRICE_CLASSES = re.compile(r"(old|was|compare|strike|before|regular|unit)", re.I)
_OUT_OF_STOCK = re.compile(r"(out ?of ?stock|sold ?out|rupture|épuis|indisponible|non disponible)", re.I)
_IN_STOCK = re.compile(r"(in ?stock|en stock|disponible|available)", re.I)


@dataclass
class SiteConfig:
    title: Optional[str] = None
    price: Optional[str] = None
    image: Optional[str] = None
    availability: Optional[str] = None
    currency: Optional[str] = None  # sélecteur CSS de la devise
    default_currency: Optional[str] = None  # devise fixe, ex. "MAD"


def load_site_configs(path: str | Path) -> dict[str, SiteConfig]:
    """Charge sites.yaml : { "domaine.com": {title: ..., price: ...}, ... }."""
    raw = yaml.safe_load(Path(path).read_text(encoding="utf-8")) or {}
    allowed = set(SiteConfig.__dataclass_fields__)
    configs: dict[str, SiteConfig] = {}
    for domain, values in raw.items():
        if not isinstance(values, dict):
            continue
        unknown = set(values) - allowed
        if unknown:
            raise ValueError(f"{domain}: clés inconnues {sorted(unknown)}")
        key = domain.lower().removeprefix("www.")
        configs[key] = SiteConfig(**values)
    return configs


def _select_value(soup: BeautifulSoup, spec: Optional[str]) -> Optional[str]:
    if not spec:
        return None
    css, _, attr = spec.partition("@")
    element = soup.select_one(css.strip())
    if element is None:
        return None
    if attr:
        value = element.get(attr.strip())
    elif element.name == "meta":
        value = element.get("content")
    else:
        value = element.get_text(" ", strip=True)
    value = value.strip() if isinstance(value, str) else None
    return value or None


def _meta(soup: BeautifulSoup, *names: str) -> Optional[str]:
    for name in names:
        tag = soup.find("meta", attrs={"property": name}) or soup.find("meta", attrs={"name": name})
        if tag and tag.get("content"):
            return tag["content"].strip()
    return None


def _itemprop(soup: BeautifulSoup, prop: str) -> Optional[str]:
    tag = soup.find(attrs={"itemprop": prop})
    if not isinstance(tag, Tag):
        return None
    value = tag.get("content") or tag.get("href") or tag.get_text(" ", strip=True)
    return value.strip() if isinstance(value, str) and value.strip() else None


class GenericParser:
    name = "generic"

    def __init__(self, config: Optional[SiteConfig] = None) -> None:
        self.config = config

    def parse(self, html: str, url: str) -> list[Product]:
        soup = BeautifulSoup(html, "html.parser")
        cfg = self.config
        if cfg:
            self.name = "custom"
            title = _select_value(soup, cfg.title)
            price, currency = parse_price(_select_value(soup, cfg.price))
            image = _select_value(soup, cfg.image)
            stock_text = _select_value(soup, cfg.availability)
            currency = _select_value(soup, cfg.currency) or cfg.default_currency or currency
        else:
            title = _meta(soup, "og:title") or self._first_text(soup, "h1") or self._page_title(soup)
            price, currency = self._heuristic_price(soup)
            image = _meta(soup, "og:image")
            stock_text = _meta(soup, "product:availability", "og:availability") or _itemprop(
                soup, "availability"
            )

        if not title or price is None:
            return []
        return [
            Product(
                url=url,
                title=title.strip(),
                price=price,
                currency=currency,
                in_stock=self._stock_flag(stock_text),
                image=image,
                source=self.name,
            )
        ]

    # -- heuristiques -------------------------------------------------------
    @staticmethod
    def _first_text(soup: BeautifulSoup, tag: str) -> Optional[str]:
        element = soup.find(tag)
        return element.get_text(" ", strip=True) if element else None

    @staticmethod
    def _page_title(soup: BeautifulSoup) -> Optional[str]:
        return soup.title.get_text(strip=True) if soup.title else None

    def _heuristic_price(self, soup: BeautifulSoup) -> tuple[Optional[float], Optional[str]]:
        meta_price = _meta(soup, "product:price:amount", "og:price:amount")
        meta_currency = _meta(soup, "product:price:currency", "og:price:currency")
        if meta_price:
            price, currency = parse_price(meta_price)
            if price is not None:
                return price, (meta_currency or currency)

        item_price = _itemprop(soup, "price")
        if item_price:
            price, currency = parse_price(item_price)
            if price is not None:
                return price, (_itemprop(soup, "priceCurrency") or currency)

        for element in soup.find_all(class_=re.compile("price", re.I)):
            classes = " ".join(element.get("class", []))
            if _SKIP_PRICE_CLASSES.search(classes):
                continue
            price, currency = parse_price(element.get_text(" ", strip=True))
            if price is not None:
                return price, currency
        return None, None

    @staticmethod
    def _stock_flag(text: Optional[str]) -> Optional[bool]:
        if not text:
            return None
        if _OUT_OF_STOCK.search(text):
            return False
        if _IN_STOCK.search(text):
            return True
        return None


def config_for(url: str, configs: dict[str, SiteConfig]) -> Optional[SiteConfig]:
    return configs.get(domain_of(url))
