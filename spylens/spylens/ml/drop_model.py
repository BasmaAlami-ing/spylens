"""US25 — probabilité de baisse du prix (XGBoost).

Entraîner et évaluer (reproductible) :
    python -m spylens.ml.drop_model train

Le modèle est enregistré dans ``spylens/models/drop_model.json`` (+ ``drop_model.meta.json``)
et utilisé par la route ``POST /ml/drop-probability``.

Évaluation sur des **produits jamais vus** : les produits sont répartis 70 % entraînement /
15 % validation (arrêt anticipé) / 15 % test. Le test n'est utilisé qu'une fois, à la fin.
"""
from __future__ import annotations

import argparse
import json
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterable, Optional

import numpy as np
import pandas as pd

from .drop_dataset import SEED, generate
from .drop_features import (DROP_THRESHOLD, FEATURES, HORIZON, MIN_HISTORY_DAYS,
                            compute_features, describe, label_drop)
from .forecast import to_daily

MODEL_DIR = Path(__file__).resolve().parent.parent.parent / "models"
MODEL_PATH = MODEL_DIR / "drop_model.json"
META_PATH = MODEL_DIR / "drop_model.meta.json"

# API native d'XGBoost (pas de scikit-learn : ses DLL sont bloquées par Windows App Control sur le poste de dev)
XGB_PARAMS = dict(
    objective="binary:logistic", eval_metric="logloss",
    eta=0.05, max_depth=4, min_child_weight=5, subsample=0.8, colsample_bytree=0.8, reg_lambda=1.0,
    nthread=4,
)
MAX_ROUNDS = 600
EARLY_STOPPING = 40


# ---------------------------------------------------------------------------
# Données
# ---------------------------------------------------------------------------
def build_dataset(series: Iterable[tuple[str, pd.Series]]) -> pd.DataFrame:
    """Une ligne par (produit, jour) avec au moins 14 jours de passé et 7 jours d'avenir connus."""
    frames = []
    for product_id, (profile, s) in enumerate(series):
        f = compute_features(s)
        f["label"] = label_drop(s)
        f["product_id"] = product_id
        f["profile"] = profile
        frames.append(f.iloc[MIN_HISTORY_DAYS:].dropna(subset=["label"]))
    return pd.concat(frames, ignore_index=True)


def split_by_product(df: pd.DataFrame, seed: int = SEED) -> tuple[pd.DataFrame, pd.DataFrame, pd.DataFrame]:
    ids = np.random.default_rng(seed).permutation(df["product_id"].unique())
    n = len(ids)
    train_ids, val_ids = set(ids[:int(0.70 * n)]), set(ids[int(0.70 * n):int(0.85 * n)])
    is_train, is_val = df["product_id"].isin(train_ids), df["product_id"].isin(val_ids)
    return df[is_train], df[is_val], df[~is_train & ~is_val]


# ---------------------------------------------------------------------------
# Évaluation
# ---------------------------------------------------------------------------
def roc_auc(y: np.ndarray, p: np.ndarray) -> float:
    """AUC ROC = probabilité qu'un jour « baisse » ait un score plus haut qu'un jour « sans baisse »
    (statistique de Mann-Whitney, rangs moyens en cas d'égalité)."""
    from scipy.stats import rankdata
    y = np.asarray(y).astype(bool)
    n_pos, n_neg = y.sum(), (~y).sum()
    if n_pos == 0 or n_neg == 0:
        return float("nan")
    ranks = rankdata(p)
    return float((ranks[y].sum() - n_pos * (n_pos + 1) / 2) / (n_pos * n_neg))


def average_precision(y: np.ndarray, p: np.ndarray) -> float:
    """AUC PR (précision moyenne) : Σ (Rₙ − Rₙ₋₁) × Pₙ sur les seuils décroissants."""
    y = np.asarray(y).astype(float)
    order = np.argsort(-p, kind="mergesort")
    p_sorted, y_sorted = p[order], y[order]
    tp = np.cumsum(y_sorted)
    # un point par seuil distinct (dernier indice de chaque groupe d'égalité)
    last = np.r_[np.where(np.diff(p_sorted) != 0)[0], len(p_sorted) - 1]
    precision = tp[last] / (last + 1)
    recall = tp[last] / max(y.sum(), 1)
    return float(np.sum(np.diff(np.r_[0.0, recall]) * precision))


def metrics(y: np.ndarray, p: np.ndarray) -> dict:
    y = np.asarray(y).astype(int)
    pred = p >= 0.5
    tp = int(np.sum(pred & (y == 1)))
    pc = np.clip(p, 1e-6, 1 - 1e-6)
    return {
        "roc_auc": roc_auc(y, p),
        "pr_auc": average_precision(y, p),
        "brier": float(np.mean((p - y) ** 2)),
        "log_loss": float(-np.mean(y * np.log(pc) + (1 - y) * np.log(1 - pc))),
        "accuracy": float(np.mean(pred == y)),
        "precision": float(tp / pred.sum()) if pred.sum() else 0.0,
        "recall": float(tp / (y == 1).sum()) if (y == 1).sum() else 0.0,
    }


def calibration_table(y: np.ndarray, p: np.ndarray) -> list[dict]:
    """Probabilité annoncée vs fréquence réelle, par tranche de 10 %."""
    rows = []
    for lo in np.arange(0, 1, 0.1):
        m = (p >= lo) & (p < lo + 0.1 if lo < 0.9 else p <= 1.0)
        if m.sum():
            rows.append({"bin": f"{int(lo * 100)}–{int(lo * 100 + 10)} %", "n": int(m.sum()),
                         "predicted": float(p[m].mean()), "observed": float(y[m].mean())})
    return rows


@dataclass
class TrainResult:
    model: object
    best_iteration: int
    test: dict
    baselines: dict
    calibration: list[dict]
    importance: list[tuple[str, float]]
    by_profile: list[dict]
    sizes: dict
    base_rate: float


def _logistic_baseline(tr: pd.DataFrame, te: pd.DataFrame) -> np.ndarray:
    """Régression logistique (statsmodels) sur les mêmes variables, standardisées."""
    import statsmodels.api as sm
    fill = tr[FEATURES].median()
    mean, std = tr[FEATURES].fillna(fill).mean(), tr[FEATURES].fillna(fill).std().replace(0, 1)
    Xtr = sm.add_constant(((tr[FEATURES].fillna(fill) - mean) / std).to_numpy(dtype=float))
    Xte = sm.add_constant(((te[FEATURES].fillna(fill) - mean) / std).to_numpy(dtype=float), has_constant="add")
    glm = sm.GLM(tr["label"].to_numpy(dtype=float), Xtr, family=sm.families.Binomial()).fit()
    return np.asarray(glm.predict(Xte))


def train(n_products: int = 600, seed: int = SEED) -> TrainResult:
    import xgboost as xgb

    df = build_dataset(generate(n_products, seed))
    tr, va, te = split_by_product(df, seed)
    dm = lambda d: xgb.DMatrix(d[FEATURES].to_numpy(dtype=float),            # noqa: E731
                               label=d["label"].to_numpy(dtype=int), feature_names=FEATURES)
    y = lambda d: d["label"].to_numpy(dtype=int)                             # noqa: E731

    booster = xgb.train({**XGB_PARAMS, "seed": seed}, dm(tr), num_boost_round=MAX_ROUNDS,
                        evals=[(dm(va), "validation")], early_stopping_rounds=EARLY_STOPPING,
                        verbose_eval=False)
    best = int(booster.best_iteration)
    p_test = booster.predict(dm(te), iteration_range=(0, best + 1))

    # Références : probabilité constante, régression logistique sur les mêmes variables
    base_rate = float(y(tr).mean())
    p_logreg = _logistic_baseline(tr, te)

    gain = booster.get_score(importance_type="gain")
    total = sum(gain.values()) or 1
    importance = sorted(((k, v / total) for k, v in gain.items()), key=lambda kv: -kv[1])
    model = booster

    by_profile = []
    for profile, part in te.assign(p=p_test).groupby("profile"):
        yy = part["label"].to_numpy(dtype=int)
        by_profile.append({"profile": profile, "n": len(part), "drop_rate": float(yy.mean()),
                           "mean_p": float(part["p"].mean()),
                           "accuracy": float(np.mean((part["p"].to_numpy() >= 0.5) == yy))})

    return TrainResult(
        model=model, best_iteration=best,
        test=metrics(y(te), p_test),
        baselines={"constante": metrics(y(te), np.full(len(te), base_rate)),
                   "regression_logistique": metrics(y(te), p_logreg)},
        calibration=calibration_table(y(te), p_test),
        importance=importance, by_profile=by_profile,
        sizes={"products": n_products, "train_rows": len(tr), "val_rows": len(va), "test_rows": len(te),
               "train_products": int(tr["product_id"].nunique()), "val_products": int(va["product_id"].nunique()),
               "test_products": int(te["product_id"].nunique())},
        base_rate=base_rate,
    )


def save(result: TrainResult, model_path: Path = MODEL_PATH, meta_path: Path = META_PATH) -> None:
    model_path.parent.mkdir(parents=True, exist_ok=True)
    result.model.save_model(str(model_path))
    meta = {
        "question": f"baisse d'au moins {int(DROP_THRESHOLD * 100)} % dans les {HORIZON} prochains jours",
        "features": FEATURES, "horizon_days": HORIZON, "drop_threshold": DROP_THRESHOLD,
        "min_history_days": MIN_HISTORY_DAYS, "best_iteration": result.best_iteration,
        "trained_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "seed": SEED, "sizes": result.sizes, "base_rate": result.base_rate,
        "test_metrics": result.test, "baselines": result.baselines,
    }
    meta_path.write_text(json.dumps(meta, indent=2, ensure_ascii=False), encoding="utf-8")


def report(r: TrainResult) -> str:
    f = lambda v: f"{v:.3f}"                                   # noqa: E731
    L = [f"Produits : {r.sizes['train_products']} entraînement / {r.sizes['val_products']} validation / "
         f"{r.sizes['test_products']} test ({r.sizes['test_rows']} jours de test). "
         f"Taux de baisse (entraînement) : {r.base_rate * 100:.1f} %. Arbres retenus : {r.best_iteration + 1}.\n",
         "| Modèle | AUC ROC | AUC PR | Brier | Log loss | Exactitude | Précision | Rappel |",
         "|---|---|---|---|---|---|---|---|"]
    for name, m in (("**XGBoost**", r.test), ("Régression logistique", r.baselines["regression_logistique"]),
                    ("Probabilité constante", r.baselines["constante"])):
        L.append(f"| {name} | {f(m['roc_auc'])} | {f(m['pr_auc'])} | {f(m['brier'])} | {f(m['log_loss'])} | "
                 f"{m['accuracy'] * 100:.1f} % | {m['precision'] * 100:.1f} % | {m['recall'] * 100:.1f} % |")
    L += ["\n| Probabilité annoncée | Jours | Moyenne annoncée | Baisse observée |", "|---|---|---|---|"]
    L += [f"| {c['bin']} | {c['n']} | {c['predicted'] * 100:.1f} % | {c['observed'] * 100:.1f} % |" for c in r.calibration]
    L += ["\n| Variable | Importance (gain) |", "|---|---|"]
    L += [f"| {k} | {v * 100:.1f} % |" for k, v in r.importance]
    L += ["\n| Profil (test) | Jours | Taux de baisse réel | Probabilité moyenne | Exactitude |", "|---|---|---|---|---|"]
    L += [f"| {b['profile']} | {b['n']} | {b['drop_rate'] * 100:.1f} % | {b['mean_p'] * 100:.1f} % | "
          f"{b['accuracy'] * 100:.1f} % |" for b in r.by_profile]
    return "\n".join(L)


# ---------------------------------------------------------------------------
# Prédiction (utilisée par l'API)
# ---------------------------------------------------------------------------
@dataclass
class DropPrediction:
    probability: Optional[float]
    level: Optional[str]                  # FORTE / MOYENNE / FAIBLE
    reasons: list[dict]
    history_days: int
    reason: Optional[str] = None          # pourquoi aucune probabilité


def level_of(p: float) -> str:
    return "FORTE" if p >= 0.6 else "MOYENNE" if p >= 0.3 else "FAIBLE"


class DropModel:
    def __init__(self, model_path: Path = MODEL_PATH, meta_path: Path = META_PATH):
        import xgboost as xgb
        if not model_path.exists():
            raise FileNotFoundError(f"modèle absent : {model_path} (lancer python -m spylens.ml.drop_model train)")
        self.booster = xgb.Booster()
        self.booster.load_model(str(model_path))
        self.meta = json.loads(meta_path.read_text(encoding="utf-8"))
        self.features: list[str] = self.meta["features"]
        self.iterations = (0, int(self.meta["best_iteration"]) + 1)

    def predict(self, observations, until=None, top: int = 3) -> DropPrediction:
        import xgboost as xgb
        series = to_daily(observations, until)
        if len(series) < MIN_HISTORY_DAYS:
            return DropPrediction(None, None, [], len(series),
                                  f"historique trop court ({len(series)} jours < {MIN_HISTORY_DAYS})")
        row = compute_features(series).iloc[[-1]][self.features]
        dm = xgb.DMatrix(row.to_numpy(dtype=float), feature_names=self.features)
        p = float(self.booster.predict(dm, iteration_range=self.iterations)[0])
        contribs = self.booster.predict(dm, pred_contribs=True, iteration_range=self.iterations)[0][:-1]

        order = np.argsort(-np.abs(contribs))[:top]
        reasons = [{"feature": self.features[i],
                    "text": describe(self.features[i], float(row.iloc[0, i])),
                    "effect": "HAUSSE" if contribs[i] > 0 else "BAISSE",   # effet sur la probabilité
                    "contribution": round(float(contribs[i]), 3)}
                   for i in order]
        return DropPrediction(round(p, 3), level_of(p), reasons, len(series))


def main() -> None:
    parser = argparse.ArgumentParser(description="Modèle de probabilité de baisse (US25)")
    parser.add_argument("command", choices=["train"])
    parser.add_argument("--products", type=int, default=600)
    args = parser.parse_args()
    result = train(args.products)
    save(result)
    print(report(result))
    print(f"\nModèle enregistré : {MODEL_PATH}")


if __name__ == "__main__":
    main()
