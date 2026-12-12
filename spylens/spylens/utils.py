"""Nettoyage : transforme un texte comme « 1 299,99 € » en (1299.99, "EUR")."""

from __future__ import annotations

import re
from typing import Optional
from urllib.parse import urlparse

_SYMBOLS = {"€": "EUR", "$": "USD", "£": "GBP", "¥": "JPY", "₹": "INR", "د.م": "MAD"}
_CODES = {
    "EUR", "USD", "GBP", "MAD", "CAD", "AUD", "CHF", "JPY", "INR",
    "AED", "SAR", "TND", "DZD", "EGP", "TRY",
}
_ALIASES = {"DH": "MAD", "DHS": "MAD"}
_NUMBER = re.compile(r"\d[\d\s  .,]*\d|\d")
_SPACES = re.compile(r"[\s  ]")
_WORD = re.compile(r"(?<![A-Za-z])([A-Za-z]{2,3})(?![A-Za-z])")


def detect_currency(text: str) -> Optional[str]:
    for symbol, code in _SYMBOLS.items():
        if symbol in text:
            return code
    for word in _WORD.findall(text):
        up = word.upper()
        if up in _CODES:
            return up
        if up in _ALIASES:
            return _ALIASES[up]
    return None


def _normalize_number(raw: str) -> float:
    raw = _SPACES.sub("", raw)
    has_dot, has_comma = "." in raw, "," in raw
    if has_dot and has_comma:
        decimal = "." if raw.rfind(".") > raw.rfind(",") else ","
        thousands = "," if decimal == "." else "."
        raw = raw.replace(thousands, "").replace(decimal, ".")
    elif has_dot or has_comma:
        sep = "." if has_dot else ","
        head, _, tail = raw.rpartition(sep)
        if raw.count(sep) > 1 or (len(tail) == 3 and head not in ("", "0")):
            raw = raw.replace(sep, "")  # séparateur de milliers
        else:
            raw = head.replace(sep, "") + "." + tail  # séparateur décimal
    return float(raw)


def parse_price(value) -> tuple[Optional[float], Optional[str]]:
    """Retourne (prix, devise). Accepte un nombre ou un texte. (None, None) si rien trouvé."""
    if value is None:
        return None, None
    if isinstance(value, bool):
        return None, None
    if isinstance(value, (int, float)):
        return round(float(value), 2), None
    text = str(value).strip()
    currency = detect_currency(text)
    match = _NUMBER.search(text)
    if not match:
        return None, currency
    try:
        return round(_normalize_number(match.group(0)), 2), currency
    except ValueError:
        return None, currency


def domain_of(url: str) -> str:
    host = urlparse(url).netloc.lower()
    return host[4:] if host.startswith("www.") else host


def origin_of(url: str) -> str:
    parsed = urlparse(url)
    return f"{parsed.scheme}://{parsed.netloc}"
