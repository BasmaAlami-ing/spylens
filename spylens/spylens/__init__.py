"""SpyLens : moteur d'extraction de données produit pour la veille e-commerce."""

from .models import Product, Variant
from .pipeline import Extractor, ExtractionResult

__all__ = ["Product", "Variant", "Extractor", "ExtractionResult"]
