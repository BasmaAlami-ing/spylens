"""US24 — prévision du prix à court terme (ARIMA), comparée à la prévision naïve.

Méthode (même démarche que ``auto.arima``) :

1. Les relevés sont irréguliers (le planificateur n'enregistre un relevé que si le prix change) :
   on reconstruit un prix par jour en reportant le dernier prix connu.
2. On garde les 90 derniers jours.
3. Différenciation ``d`` : d = 0 seulement si les tests KPSS et ADF concluent tous deux
   à la stationnarité ; sinon d = 1.
4. Ordres ``p`` et ``q`` (0 à 2) : modèles convergés classés par AIC.
   Avec d = 1, on essaie aussi une dérive (tendance linéaire).
5. Garde-fou : on prend le meilleur AIC dont la prévision reste plausible
   (entre 0,5 × le minimum et 1,5 × le maximum de l'historique).
6. Prévision sur 7 jours + intervalle de confiance à 80 %.

Repli sur la prévision naïve (dernier prix connu) si l'historique fait moins de 14 jours,
si le prix n'a jamais varié ou si aucun modèle convergé ne donne une prévision plausible.
"""
from __future__ import annotations

import warnings
from dataclasses import dataclass
from datetime import date, datetime, timedelta
from typing import Iterable, Optional, Union

import numpy as np
import pandas as pd

HORIZON = 7
MIN_HISTORY_DAYS = 14
MAX_HISTORY_DAYS = 90
CONFIDENCE = 0.80

DateLike = Union[date, datetime, str]


@dataclass
class ForecastPoint:
    day: date
    price: float
    lower: float
    upper: float


@dataclass
class Forecast:
    method: str                  # "ARIMA(1,1,0)", "ARIMA(0,1,1)+dérive" ou "NAIVE"
    points: list[ForecastPoint]
    naive: float                 # prévision naïve = dernier prix connu
    last_price: float
    last_date: date
    history_days: int
    reason: Optional[str] = None  # pourquoi la prévision naïve a été utilisée

    @property
    def is_naive(self) -> bool:
        return self.method == "NAIVE"


# ---------------------------------------------------------------------------
# Préparation
# ---------------------------------------------------------------------------
def _to_date(value: DateLike) -> date:
    if isinstance(value, datetime):
        return value.date()
    if isinstance(value, date):
        return value
    return pd.Timestamp(value).date()


def _to_timestamp(value: DateLike) -> pd.Timestamp:
    ts = pd.Timestamp(value)
    return ts.tz_convert(None) if ts.tzinfo is not None else ts   # tout en UTC naïf, comparable


def to_daily(observations: Iterable[tuple[DateLike, float]], until: Optional[DateLike] = None) -> pd.Series:
    """Relevés irréguliers → un prix par jour.

    Le dernier relevé d'une journée fait foi ; les jours sans relevé reprennent le prix précédent.
    ``until`` prolonge la série jusqu'à cette date (aujourd'hui, par exemple).
    """
    # Tri par instant exact (pas seulement par jour) pour que le dernier relevé de la journée l'emporte
    rows = sorted(((_to_timestamp(d), float(p)) for d, p in observations), key=lambda r: r[0])
    if not rows:
        raise ValueError("historique vide")
    per_day: dict[date, float] = {}
    for ts, p in rows:
        per_day[ts.date()] = p
    first, last = rows[0][0].date(), rows[-1][0].date()
    end = max(last, _to_date(until)) if until is not None else last
    index = pd.date_range(first, end, freq="D")
    series = pd.Series(per_day, dtype=float)
    series.index = pd.to_datetime(series.index)
    return series.reindex(index).ffill()


# ---------------------------------------------------------------------------
# Modèle
# ---------------------------------------------------------------------------
def choose_d(y: np.ndarray) -> int:
    """Différenciation prudente : d = 0 seulement si les deux tests concluent à la stationnarité.

    - KPSS (H0 : stationnaire) ne doit pas rejeter (p ≥ 5 %) ;
    - ADF  (H0 : racine unitaire, prix qui dérive au hasard) doit rejeter (p < 5 %).
    Sinon d = 1. Un prix à paliers est ainsi différencié : on ne le ramène pas vers sa moyenne.
    """
    from statsmodels.tsa.stattools import adfuller, kpss
    with warnings.catch_warnings():
        warnings.simplefilter("ignore")
        try:
            kpss_p = kpss(y, regression="c", nlags="auto")[1]
            adf_p = adfuller(y, autolag="AIC")[1]
        except Exception:
            return 1
    return 0 if (kpss_p >= 0.05 and adf_p < 0.05) else 1


def fit_arima_candidates(y: np.ndarray) -> list[tuple[str, object]]:
    """Grille p, q ∈ {0, 1, 2} (et dérive si d = 1). Modèles convergés, triés par AIC croissant."""
    from statsmodels.tsa.arima.model import ARIMA
    d = choose_d(y)
    trends = ["c"] if d == 0 else ["n", "t"]
    candidates = []
    for p in range(3):
        for q in range(3):
            for trend in trends:
                with warnings.catch_warnings():
                    warnings.simplefilter("ignore")
                    try:
                        res = ARIMA(y, order=(p, d, q), trend=trend).fit()
                    except Exception:
                        continue
                converged = (res.mle_retvals or {}).get("converged", True)
                if not converged or not np.isfinite(res.aic):
                    continue
                label = f"ARIMA({p},{d},{q})" + ("+dérive" if trend == "t" else "")
                candidates.append((label, res))
    candidates.sort(key=lambda c: c[1].aic)
    return candidates


def _plausible(mean: np.ndarray, history: np.ndarray) -> bool:
    """Garde-fou : la prévision reste entre 0,5 × le minimum et 1,5 × le maximum de l'historique."""
    return bool(np.all(np.isfinite(mean))
                and mean.min() >= 0.5 * history.min()
                and mean.max() <= 1.5 * history.max())


def _naive(series: pd.Series, horizon: int, reason: str) -> Forecast:
    last = float(series.iloc[-1])
    last_day = series.index[-1].date()
    points = [ForecastPoint(last_day + timedelta(days=i), round(last, 2), round(last, 2), round(last, 2))
              for i in range(1, horizon + 1)]
    return Forecast("NAIVE", points, round(last, 2), round(last, 2), last_day, len(series), reason)


def forecast_series(series: pd.Series, horizon: int = HORIZON) -> Forecast:
    """Prévision à partir d'une série quotidienne (déjà complétée jour par jour)."""
    series = series.dropna()
    if len(series) < MIN_HISTORY_DAYS:
        return _naive(series, horizon, f"historique trop court ({len(series)} jours < {MIN_HISTORY_DAYS})")
    series = series.iloc[-MAX_HISTORY_DAYS:]
    if series.nunique() == 1:
        return _naive(series, horizon, "prix constant sur toute la période")

    y = series.to_numpy()
    candidates = fit_arima_candidates(y)
    if not candidates:
        return _naive(series, horizon, "aucun modèle ARIMA n'a convergé")

    # Meilleur AIC dont la prévision est plausible (sinon le suivant)
    chosen = None
    for label, res in candidates:
        fc = res.get_forecast(horizon)
        mean = np.asarray(fc.predicted_mean)
        if _plausible(mean, y):
            chosen = (label, mean, np.asarray(fc.conf_int(alpha=1 - CONFIDENCE)))
            break
    if chosen is None:
        return _naive(series, horizon, "aucune prévision ARIMA plausible")
    label, mean, ci = chosen
    last_day = series.index[-1].date()
    points = [
        ForecastPoint(
            day=last_day + timedelta(days=i + 1),
            price=round(max(float(mean[i]), 0.0), 2),
            lower=round(max(float(ci[i, 0]), 0.0), 2),
            upper=round(max(float(ci[i, 1]), 0.0), 2),
        )
        for i in range(horizon)
    ]
    last = round(float(series.iloc[-1]), 2)
    return Forecast(label, points, last, last, last_day, len(series))


def forecast(observations: Iterable[tuple[DateLike, float]],
             horizon: int = HORIZON,
             until: Optional[DateLike] = None) -> Forecast:
    """Prévision à partir des relevés bruts (dates irrégulières)."""
    return forecast_series(to_daily(observations, until), horizon)
