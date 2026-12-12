"""Service FastAPI : expose le moteur d'extraction via HTTP pour Spring Boot."""

from __future__ import annotations

from pathlib import Path
from typing import Optional

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field, HttpUrl

from .ml.forecast import forecast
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


# ---------------------------------------------------------------------------
# US24 — Prévision du prix (ARIMA)
# ---------------------------------------------------------------------------
class PricePointIn(BaseModel):
    date: str = Field(description="Date ISO du relevé", examples=["2026-12-01T08:00:00Z"])
    price: float = Field(gt=0, examples=[129.9])


class ForecastRequest(BaseModel):
    history: list[PricePointIn] = Field(min_length=1)
    horizon: int = Field(default=7, ge=1, le=30)
    until: Optional[str] = Field(default=None, description="Prolonge la série jusqu'à cette date (aujourd'hui)")


class ForecastPointOut(BaseModel):
    date: str
    price: float
    lower: float
    upper: float


class ForecastOut(BaseModel):
    method: str
    horizon: int
    last_price: float
    last_date: str
    naive: float
    history_days: int
    reason: Optional[str]
    points: list[ForecastPointOut]


@app.post(
    "/ml/forecast",
    response_model=ForecastOut,
    summary="Prévision du prix sur N jours (ARIMA, repli sur la prévision naïve)",
)
def ml_forecast(req: ForecastRequest) -> ForecastOut:
    try:
        f = forecast([(p.date, p.price) for p in req.history], horizon=req.horizon, until=req.until)
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e))
    return ForecastOut(
        method=f.method,
        horizon=req.horizon,
        last_price=f.last_price,
        last_date=f.last_date.isoformat(),
        naive=f.naive,
        history_days=f.history_days,
        reason=f.reason,
        points=[ForecastPointOut(date=p.day.isoformat(), price=p.price, lower=p.lower, upper=p.upper)
                for p in f.points],
    )


# ---------------------------------------------------------------------------
# US25 — Probabilité de baisse (XGBoost)
# ---------------------------------------------------------------------------
_drop_model = None


def _get_drop_model():
    """Chargé à la première demande (le fichier pèse ~650 Ko)."""
    global _drop_model
    if _drop_model is None:
        from .ml.drop_model import DropModel
        _drop_model = DropModel()
    return _drop_model


class DropRequest(BaseModel):
    history: list[PricePointIn] = Field(min_length=1)
    until: Optional[str] = Field(default=None, description="Prolonge la série jusqu'à cette date (aujourd'hui)")


class DropReasonOut(BaseModel):
    feature: str
    text: str
    effect: str          # HAUSSE / BAISSE : effet sur la probabilité
    contribution: float


class DropOut(BaseModel):
    probability: Optional[float] = Field(description="Entre 0 et 1 ; null si l'historique est trop court")
    level: Optional[str] = Field(description="FORTE (≥ 60 %), MOYENNE (30-60 %), FAIBLE (< 30 %)")
    horizon_days: int
    drop_threshold_pct: float
    history_days: int
    reason: Optional[str]
    model_trained_at: str
    reasons: list[DropReasonOut]


@app.post(
    "/ml/drop-probability",
    response_model=DropOut,
    summary="Probabilité d'une baisse d'au moins 2 % dans les 7 prochains jours (XGBoost)",
)
def ml_drop_probability(req: DropRequest) -> DropOut:
    try:
        model = _get_drop_model()
    except FileNotFoundError as e:
        raise HTTPException(status_code=503, detail=str(e))
    try:
        pred = model.predict([(p.date, p.price) for p in req.history], until=req.until)
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e))
    return DropOut(
        probability=pred.probability,
        level=pred.level,
        horizon_days=model.meta["horizon_days"],
        drop_threshold_pct=model.meta["drop_threshold"] * 100,
        history_days=pred.history_days,
        reason=pred.reason,
        model_trained_at=model.meta["trained_at"],
        reasons=[DropReasonOut(**r) for r in pred.reasons],
    )


@app.get("/health", summary="Vérification de l'état du service")
def health() -> dict:
    return {"status": "ok"}
