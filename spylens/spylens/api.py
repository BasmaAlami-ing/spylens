"""Service FastAPI : expose le moteur d'extraction via HTTP pour Spring Boot."""

from __future__ import annotations

from pathlib import Path
from typing import Optional

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, HttpUrl

from .pipeline import Extractor
from .parsers.generic import load_site_configs

# ---------------------------------------------------------------------------
# Chargement optionnel du fichier sites.yaml
# ---------------------------------------------------------------------------
_SITES_FILE = Path(__file__).parent.parent / "sites.yaml"
_site_configs = load_site_configs(_SITES_FILE) if _SITES_FILE.exists() else {}

_extractor = Extractor(site_configs=_site_configs)

# ---------------------------------------------------------------------------
# Application FastAPI
# ---------------------------------------------------------------------------
app = FastAPI(
    title="SpyLens Extraction Service",
    description="Moteur d'extraction de produits — appelé par l'API Spring Boot",
    version="0.1.0",
)


# ---------------------------------------------------------------------------
# Schémas de requête / réponse
# ---------------------------------------------------------------------------
class ProductRequest(BaseModel):
    url: HttpUrl


class StoreRequest(BaseModel):
    url: HttpUrl
    limit: Optional[int] = None


class VariantOut(BaseModel):
    title: str
    price: Optional[float]
    sku: Optional[str]
    in_stock: Optional[bool]


class ProductOut(BaseModel):
    url: str
    title: str
    price: Optional[float]
    currency: Optional[str]
    in_stock: Optional[bool]
    image: Optional[str]
    vendor: Optional[str]
    sku: Optional[str]
    variants: list[VariantOut]
    source: str
    scraped_at: str


class ExtractionError(BaseModel):
    url: str
    errors: list[str]


# ---------------------------------------------------------------------------
# Endpoints
# ---------------------------------------------------------------------------
@app.post(
    "/extract/product",
    response_model=ProductOut,
    summary="Extraire un produit depuis son URL",
)
def extract_product(req: ProductRequest) -> ProductOut:
    """
    Reçoit une URL de page produit, retourne les données extraites.
    - **422** si l'URL est invalide
    - **404** si aucun produit n'a pu être extrait
    - **502** si le téléchargement a échoué
    """
    result = _extractor.extract_product(str(req.url))

    if not result.ok:
        fetch_errors = [e for e in result.errors if e.startswith("fetch:")]
        if fetch_errors:
            raise HTTPException(status_code=502, detail={"errors": result.errors})
        raise HTTPException(status_code=404, detail={"errors": result.errors})

    p = result.products[0]
    return ProductOut(
        url=p.url,
        title=p.title,
        price=p.price,
        currency=p.currency,
        in_stock=p.in_stock,
        image=p.image,
        vendor=p.vendor,
        sku=p.sku,
        variants=[
            VariantOut(title=v.title, price=v.price, sku=v.sku, in_stock=v.in_stock)
            for v in p.variants
        ],
        source=p.source,
        scraped_at=p.scraped_at,
    )


@app.post(
    "/extract/store",
    response_model=list[ProductOut],
    summary="Extraire le catalogue d'une boutique Shopify",
)
def extract_store(req: StoreRequest) -> list[ProductOut]:
    """
    Reçoit l'URL d'une boutique Shopify, retourne la liste des produits.
    - **404** si aucun produit n'a pu être extrait
    - **502** si le téléchargement a échoué
    """
    result = _extractor.extract_store(str(req.url), limit=req.limit)

    if not result.ok:
        fetch_errors = [e for e in result.errors if e.startswith("fetch:")]
        if fetch_errors:
            raise HTTPException(status_code=502, detail={"errors": result.errors})
        raise HTTPException(status_code=404, detail={"errors": result.errors})

    return [
        ProductOut(
            url=p.url,
            title=p.title,
            price=p.price,
            currency=p.currency,
            in_stock=p.in_stock,
            image=p.image,
            vendor=p.vendor,
            sku=p.sku,
            variants=[
                VariantOut(title=v.title, price=v.price, sku=v.sku, in_stock=v.in_stock)
                for v in p.variants
            ],
            source=p.source,
            scraped_at=p.scraped_at,
        )
        for p in result.products
    ]


@app.get("/health", summary="Vérification de l'état du service")
def health() -> dict:
    return {"status": "ok"}
