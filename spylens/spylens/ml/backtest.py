"""US24 — évaluation de la prévision : ARIMA contre prévision naïve (dernier prix connu).

Usage :  python -m spylens.ml.backtest            (100 produits, 4 dates de départ)
         python -m spylens.ml.backtest --series 20

Jeu de test synthétique et reproductible (graine 42), 90 jours par produit :
  PALIERS            (30 %) prix fixe avec 1 à 3 changements de tarif (±5 à 20 %)
  MARCHE_ALEATOIRE   (30 %) variation quotidienne aléatoire (±1 %)
  TENDANCE           (20 %) hausse ou baisse régulière (±0,3 %/jour) + bruit
  PROMO_HEBDO        (20 %) -15 % du vendredi au dimanche chaque semaine

Validation « à origine glissante » : on coupe la série aux jours 60, 67, 74 et 81,
on prévoit les 7 jours suivants et on compare aux vrais prix.
MAE = moyenne des |prévision − prix réel| (en €) ; MAE % = la même chose en % du prix réel.
"""
from __future__ import annotations

import argparse
import os
from collections import defaultdict
from concurrent.futures import ProcessPoolExecutor
from dataclasses import dataclass

import numpy as np
import pandas as pd

from .forecast import HORIZON, forecast_series

SEED = 42
DAYS = 90
ORIGINS = (60, 67, 74, 81)
PROFILES = (("PALIERS", 0.30), ("MARCHE_ALEATOIRE", 0.30), ("TENDANCE", 0.20), ("PROMO_HEBDO", 0.20))


@dataclass
class Case:
    profile: str
    origin: int
    method: str
    actual: np.ndarray
    arima: np.ndarray
    naive: np.ndarray


# ---------------------------------------------------------------------------
# Jeu de test
# ---------------------------------------------------------------------------
def generate(n_series: int = 100, seed: int = SEED) -> list[tuple[str, pd.Series]]:
    rng = np.random.default_rng(seed)
    index = pd.date_range("2026-08-01", periods=DAYS, freq="D")
    names = [p for p, _ in PROFILES]
    weights = [w for _, w in PROFILES]
    out = []
    for _ in range(n_series):
        profile = names[rng.choice(len(names), p=weights)]
        base = 10 * np.exp(rng.uniform(0, np.log(50)))                 # 10 € à 500 €
        t = np.arange(DAYS)
        if profile == "PALIERS":
            prices = np.full(DAYS, base)
            for day in sorted(rng.choice(np.arange(10, DAYS - 5), size=rng.integers(1, 4), replace=False)):
                prices[day:] *= 1 + rng.choice([-1, 1]) * rng.uniform(0.05, 0.20)
        elif profile == "MARCHE_ALEATOIRE":
            prices = base * np.cumprod(1 + rng.normal(0, 0.01, DAYS))
        elif profile == "TENDANCE":
            prices = base * (1 + rng.choice([-1, 1]) * 0.003 * t) * (1 + rng.normal(0, 0.005, DAYS))
        else:  # PROMO_HEBDO
            weekend = np.isin(index.day_of_week, [4, 5, 6])
            prices = base * np.where(weekend, 0.85, 1.0) * (1 + rng.normal(0, 0.003, DAYS))
        out.append((profile, pd.Series(np.round(prices, 2), index=index)))
    return out


# ---------------------------------------------------------------------------
# Évaluation
# ---------------------------------------------------------------------------
def _evaluate_one(args: tuple[str, pd.Series, int]) -> Case:
    profile, series, origin = args
    train, actual = series.iloc[:origin], series.iloc[origin:origin + HORIZON].to_numpy()
    f = forecast_series(train, HORIZON)
    return Case(profile, origin, f.method,
                actual,
                np.array([p.price for p in f.points]),
                np.full(HORIZON, f.naive))


def run(n_series: int = 100, workers: int | None = None) -> list[Case]:
    jobs = [(profile, s, o) for profile, s in generate(n_series) for o in ORIGINS]
    with ProcessPoolExecutor(max_workers=workers or os.cpu_count()) as pool:
        return list(pool.map(_evaluate_one, jobs, chunksize=4))


def _mae(cases: list[Case], model: str, pct: bool = False, horizon: int | None = None) -> float:
    errors = []
    for c in cases:
        pred = c.arima if model == "arima" else c.naive
        sl = slice(horizon - 1, horizon) if horizon else slice(None)
        err = np.abs(pred[sl] - c.actual[sl])
        errors.extend(err / c.actual[sl] * 100 if pct else err)
    return float(np.mean(errors))


def report(cases: list[Case]) -> str:
    lines = []
    n_naive = sum(c.method == "NAIVE" for c in cases)
    lines.append(f"{len(cases)} prévisions ({len(cases) // len(ORIGINS)} produits × {len(ORIGINS)} dates de départ), "
                 f"{n_naive} repli(s) sur la prévision naïve.\n")

    lines.append("| | MAE (€) | MAE (% du prix) |")
    lines.append("|---|---|---|")
    for model, label in (("arima", "ARIMA"), ("naive", "Naïve (dernier prix)")):
        lines.append(f"| {label} | {_mae(cases, model):.2f} | {_mae(cases, model, pct=True):.2f} % |")
    gain = (1 - _mae(cases, "arima", True) / _mae(cases, "naive", True)) * 100
    lines.append(f"\nÉcart relatif d'ARIMA par rapport à la naïve (MAE %) : {gain:+.1f} % "
                 f"({'meilleur' if gain > 0 else 'moins bon'}).\n")

    lines.append("| Horizon | " + " | ".join(f"J+{h}" for h in range(1, HORIZON + 1)) + " |")
    lines.append("|---|" + "---|" * HORIZON)
    for model, label in (("arima", "ARIMA"), ("naive", "Naïve")):
        lines.append(f"| {label} (MAE %) | " + " | ".join(
            f"{_mae(cases, model, True, h):.2f}" for h in range(1, HORIZON + 1)) + " |")

    lines.append("\n| Profil | Prévisions | MAE % ARIMA | MAE % naïve | ARIMA meilleur dans |")
    lines.append("|---|---|---|---|---|")
    by_profile: dict[str, list[Case]] = defaultdict(list)
    for c in cases:
        by_profile[c.profile].append(c)
    for profile, _ in PROFILES:
        cs = by_profile.get(profile, [])
        if not cs:
            continue
        wins = sum(np.mean(np.abs(c.arima - c.actual)) < np.mean(np.abs(c.naive - c.actual)) for c in cs)
        ties = sum(np.isclose(np.mean(np.abs(c.arima - c.actual)), np.mean(np.abs(c.naive - c.actual))) for c in cs)
        lines.append(f"| {profile} | {len(cs)} | {_mae(cs, 'arima', True):.2f} % | {_mae(cs, 'naive', True):.2f} % | "
                     f"{wins}/{len(cs)} (égalité : {ties}) |")

    methods: dict[str, int] = defaultdict(int)
    for c in cases:
        methods[c.method.split("(")[0] + ("+dérive" if "dérive" in c.method else "")] += 1
    lines.append("\nModèles retenus : " + ", ".join(f"{m} × {k}" for m, k in sorted(methods.items())))
    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser(description="Backtest ARIMA vs prévision naïve (US24)")
    parser.add_argument("--series", type=int, default=100)
    parser.add_argument("--workers", type=int, default=None)
    args = parser.parse_args()
    print(report(run(args.series, args.workers)))


if __name__ == "__main__":
    main()
