"""US25 — jeu de données synthétique et reproductible pour le modèle « probabilité de baisse ».

600 produits × 120 jours, prix de 10 € à 500 €. Sept comportements, dont certains rendent
les baisses prévisibles (promotions périodiques, retour après une hausse, tendance) et
d'autres non (marche aléatoire, changements de tarif) :

  PROMO_HEBDO        15 %  -10 à -20 % chaque week-end (ven. → dim.)
  PROMO_MENSUELLE    15 %  -10 à -25 % pendant 4 jours, tous les 25 à 35 jours
  HAUSSE_TEMPORAIRE  15 %  hausses de +10 à +20 % pendant 3 à 10 jours puis retour au prix normal
  PALIERS            20 %  changements de tarif imprévisibles (±5 à 20 %, environ tous les 25 jours)
  TENDANCE_BAISSE    10 %  -0,4 %/jour en moyenne
  TENDANCE_HAUSSE    10 %  +0,4 %/jour en moyenne
  MARCHE_ALEATOIRE   15 %  ±1,2 % par jour au hasard
"""
from __future__ import annotations

import numpy as np
import pandas as pd

SEED = 7
DAYS = 120
PROFILES = (
    ("PROMO_HEBDO", 0.15), ("PROMO_MENSUELLE", 0.15), ("HAUSSE_TEMPORAIRE", 0.15),
    ("PALIERS", 0.20), ("TENDANCE_BAISSE", 0.10), ("TENDANCE_HAUSSE", 0.10), ("MARCHE_ALEATOIRE", 0.15),
)


def generate(n_products: int = 600, seed: int = SEED, days: int = DAYS) -> list[tuple[str, pd.Series]]:
    rng = np.random.default_rng(seed)
    names = [p for p, _ in PROFILES]
    weights = np.array([w for _, w in PROFILES])
    out = []
    for _ in range(n_products):
        start = pd.Timestamp("2026-07-01") + pd.Timedelta(days=int(rng.integers(0, 7)))
        index = pd.date_range(start, periods=days, freq="D")
        profile = names[rng.choice(len(names), p=weights / weights.sum())]
        base = 10 * np.exp(rng.uniform(0, np.log(50)))
        t = np.arange(days)
        factor = np.ones(days)

        if profile == "PROMO_HEBDO":
            factor[np.isin(index.day_of_week, [4, 5, 6])] = 1 - rng.uniform(0.10, 0.20)
        elif profile == "PROMO_MENSUELLE":
            cycle, offset, depth = int(rng.integers(25, 36)), int(rng.integers(0, 25)), rng.uniform(0.10, 0.25)
            for s in range(offset, days, cycle):
                factor[s:s + 4] = 1 - depth
        elif profile == "HAUSSE_TEMPORAIRE":
            d = int(rng.integers(5, 20))
            while d < days:
                length = int(rng.integers(3, 11))
                factor[d:d + length] = 1 + rng.uniform(0.10, 0.20)
                d += length + int(rng.integers(8, 25))
        elif profile == "PALIERS":
            level = 1.0
            for d in range(days):
                if d > 0 and rng.random() < 1 / 25:
                    level *= 1 + rng.choice([-1, 1]) * rng.uniform(0.05, 0.20)
                factor[d] = level
        elif profile == "TENDANCE_BAISSE":
            factor = (1 - 0.004 * t) * (1 + rng.normal(0, 0.005, days))
        elif profile == "TENDANCE_HAUSSE":
            factor = (1 + 0.004 * t) * (1 + rng.normal(0, 0.005, days))
        else:  # MARCHE_ALEATOIRE
            factor = np.cumprod(1 + rng.normal(0, 0.012, days))

        noise = 1 + rng.normal(0, 0.002, days) if profile not in ("PALIERS",) else 1
        out.append((profile, pd.Series(np.round(base * factor * noise, 2), index=index)))
    return out
