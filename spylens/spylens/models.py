"""Le « moule » commun : tous les parseurs rangent leurs résultats dans ces classes."""

from __future__ import annotations

from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone
from typing import Optional


def _now() -> str:
    return datetime.now(timezone.utc).isoformat()


@dataclass
class Variant:
    title: str = ""
    price: Optional[float] = None
    sku: Optional[str] = None
    in_stock: Optional[bool] = None


@dataclass
class Product:
    url: str
    title: str
    price: Optional[float] = None
    currency: Optional[str] = None
    in_stock: Optional[bool] = None
    image: Optional[str] = None
    vendor: Optional[str] = None
    sku: Optional[str] = None
    variants: list[Variant] = field(default_factory=list)
    source: str = ""  # nom du parseur qui a produit ce résultat
    scraped_at: str = field(default_factory=_now)

    def validate(self) -> list[str]:
        """Retourne la liste des problèmes (vide = produit valide)."""
        problems: list[str] = []
        if not (self.title or "").strip():
            problems.append("titre vide")
        if self.price is None:
            problems.append("prix manquant")
        elif self.price < 0:
            problems.append("prix négatif")
        if not (self.url or "").startswith(("http://", "https://")):
            problems.append("URL invalide")
        return problems

    def to_dict(self) -> dict:
        return asdict(self)
