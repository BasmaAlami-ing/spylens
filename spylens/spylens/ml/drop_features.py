"""US25 — variables d'entrée et étiquette du modèle « probabilité de baisse ».

Question posée au modèle : le prix va-t-il baisser d'au moins 2 % dans les 7 prochains jours ?

Toutes les variables du jour t sont calculées avec les prix des jours ≤ t uniquement
(fenêtres glissantes « vers le passé ») : le modèle ne voit jamais l'avenir.
Seule l'étiquette regarde les jours t+1 … t+7.
"""
from __future__ import annotations

import numpy as np
import pandas as pd

HORIZON = 7
DROP_THRESHOLD = 0.02          # baisse d'au moins 2 %
MIN_HISTORY_DAYS = 14
SMALL_MOVE = 0.005             # une variation de moins de 0,5 % n'est pas comptée comme baisse

FEATURES = [
    "ret_1", "ret_3", "ret_7", "ret_14",          # variation du prix sur 1, 3, 7, 14 jours
    "pos_max30", "pos_min30", "pos_med30",        # position par rapport au plus haut / plus bas / médiane 30 j
    "vol_7", "vol_30",                            # volatilité (écart-type des variations quotidiennes)
    "days_since_change", "days_since_drop",       # jours depuis le dernier changement / la dernière baisse
    "drops_30",                                   # nombre de baisses sur 30 jours
    "zscore_30",                                  # z-score robuste de l'US23 (médiane / MAD sur 30 j)
    "dow",                                        # jour de la semaine (0 = lundi)
]


def _days_since(flags: pd.Series) -> pd.Series:
    """Nombre de jours depuis le dernier True (NaN s'il n'y en a jamais eu)."""
    idx = np.arange(len(flags), dtype=float)
    last = pd.Series(np.where(flags.to_numpy(), idx, np.nan), index=flags.index).ffill()
    return pd.Series(idx, index=flags.index) - last


def compute_features(prices: pd.Series) -> pd.DataFrame:
    """Une ligne de variables par jour. ``prices`` : série quotidienne indexée par date."""
    p = prices.astype(float)
    r = p.pct_change()
    med30 = p.rolling(30, min_periods=7).median()
    mad30 = (p - med30).abs().rolling(30, min_periods=7).median()

    changed = (r.abs() > 1e-9)
    dropped = r < -SMALL_MOVE

    df = pd.DataFrame(index=p.index)
    for k in (1, 3, 7, 14):
        df[f"ret_{k}"] = p / p.shift(k) - 1
    df["pos_max30"] = p / p.rolling(30, min_periods=7).max() - 1
    df["pos_min30"] = p / p.rolling(30, min_periods=7).min() - 1
    df["pos_med30"] = p / med30 - 1
    df["vol_7"] = r.rolling(7, min_periods=5).std()
    df["vol_30"] = r.rolling(30, min_periods=7).std()
    df["days_since_change"] = _days_since(changed)
    df["days_since_drop"] = _days_since(dropped)
    df["drops_30"] = dropped.astype(float).rolling(30, min_periods=1).sum()
    z = 0.6745 * (p - med30) / mad30.replace(0, np.nan)
    df["zscore_30"] = z.fillna(0.0).clip(-50, 50)
    df["dow"] = p.index.day_of_week.astype(float)
    return df[FEATURES]


def label_drop(prices: pd.Series, horizon: int = HORIZON, threshold: float = DROP_THRESHOLD) -> pd.Series:
    """1 si le prix minimum des ``horizon`` jours suivants est ≤ prix du jour × (1 − seuil).

    NaN pour les derniers jours (avenir inconnu).
    """
    p = prices.astype(float).to_numpy()
    out = np.full(len(p), np.nan)
    for t in range(len(p) - horizon):
        out[t] = float(p[t + 1:t + 1 + horizon].min() <= p[t] * (1 - threshold))
    return pd.Series(out, index=prices.index)


# ---------------------------------------------------------------------------
# Explications en français (pour les contributions SHAP)
# ---------------------------------------------------------------------------
DAYS = ["lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche"]


def _pct(v: float) -> str:
    return f"{abs(v) * 100:.1f}".replace(".", ",").replace(",0", "") + " %"


def describe(feature: str, value: float) -> str:
    """Phrase courte décrivant la valeur d'une variable."""
    if value is None or (isinstance(value, float) and np.isnan(value)):
        return {"days_since_drop": "aucune baisse de prix récente"}.get(feature, f"{feature} inconnu")
    if feature.startswith("ret_"):
        k = feature.split("_")[1]
        if abs(value) < 1e-9:
            return f"prix inchangé sur {k} jour{'s' if k != '1' else ''}"
        return f"prix {'en hausse' if value > 0 else 'en baisse'} de {_pct(value)} sur {k} jour{'s' if k != '1' else ''}"
    if feature == "pos_max30":
        return "prix à son plus haut sur 30 jours" if value > -1e-9 else f"prix {_pct(value)} sous son plus haut sur 30 jours"
    if feature == "pos_min30":
        return "prix à son plus bas sur 30 jours" if value < 1e-9 else f"prix {_pct(value)} au-dessus de son plus bas sur 30 jours"
    if feature == "pos_med30":
        if abs(value) < 0.005:
            return "prix proche de son niveau habituel (médiane 30 jours)"
        return f"prix {_pct(value)} {'au-dessus' if value > 0 else 'en dessous'} de sa médiane sur 30 jours"
    if feature in ("vol_7", "vol_30"):
        days = feature.split("_")[1]
        return f"variations quotidiennes de ±{_pct(value)} sur {days} jours"
    if feature == "days_since_change":
        return f"prix inchangé depuis {int(value)} jour{'s' if value >= 2 else ''}"
    if feature == "days_since_drop":
        return f"dernière baisse il y a {int(value)} jour{'s' if value >= 2 else ''}"
    if feature == "drops_30":
        n = int(value)
        return f"{n} baisse{'s' if n >= 2 else ''} de prix sur les 30 derniers jours"
    if feature == "zscore_30":
        return f"écart inhabituel à l'historique (z = {value:.1f})".replace(".", ",")
    if feature == "dow":
        return f"aujourd'hui : {DAYS[int(value) % 7]}"
    return f"{feature} = {value:.3g}"
