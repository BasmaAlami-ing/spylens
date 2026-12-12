"""US25 — probabilité de baisse (XGBoost) : variables, métriques, modèle enregistré et route."""
from __future__ import annotations

from datetime import date, timedelta

import numpy as np
import pandas as pd
import pytest
from fastapi.testclient import TestClient

from spylens.api import app
from spylens.ml.drop_dataset import generate
from spylens.ml.drop_features import FEATURES, compute_features, describe, label_drop
from spylens.ml.drop_model import (META_PATH, MODEL_PATH, DropModel, average_precision, build_dataset,
                                   level_of, roc_auc, split_by_product, train)

client = TestClient(app)
START = date(2026, 9, 1)


def _series(values) -> pd.Series:
    return pd.Series(list(values), index=pd.date_range(START, periods=len(values), freq="D"), dtype=float)


def _history(values) -> list[dict]:
    return [{"date": (START + timedelta(days=i)).isoformat(), "price": v} for i, v in enumerate(values)]


# ---------------------------------------------------------------------------
# Variables et étiquette
# ---------------------------------------------------------------------------
def test_features_never_look_at_the_future():
    s = generate(3)[0][1]
    future_changed = s.copy()
    future_changed.iloc[60:] *= 3
    a, b = compute_features(s).iloc[:60], compute_features(future_changed).iloc[:60]
    pd.testing.assert_frame_equal(a, b)
    assert list(compute_features(s).columns) == FEATURES


def test_label_is_a_2_percent_drop_within_7_days():
    s = _series([100] * 5 + [98.5] + [100] * 10)          # -1,5 % : pas une baisse
    assert label_drop(s).iloc[0] == 0
    s = _series([100] * 5 + [97.9] + [100] * 10)          # -2,1 % au 5e jour : baisse
    assert label_drop(s).iloc[0] == 1
    assert label_drop(s).iloc[-7:].isna().all()           # avenir inconnu


def test_split_keeps_each_product_in_a_single_set():
    df = build_dataset(generate(40))
    tr, va, te = split_by_product(df)
    sets = [set(tr.product_id), set(va.product_id), set(te.product_id)]
    assert not (sets[0] & sets[1]) and not (sets[0] & sets[2]) and not (sets[1] & sets[2])
    assert len(tr) + len(va) + len(te) == len(df)


# ---------------------------------------------------------------------------
# Métriques (sans scikit-learn)
# ---------------------------------------------------------------------------
def test_roc_auc_matches_pairwise_definition():
    rng = np.random.default_rng(0)
    y = rng.integers(0, 2, 200)
    p = np.round(rng.random(200), 1)                      # beaucoup d'égalités
    pos, neg = p[y == 1], p[y == 0]
    pairwise = np.mean([(a > b) + 0.5 * (a == b) for a in pos for b in neg])
    assert roc_auc(y, p) == pytest.approx(pairwise)


def test_average_precision_simple_cases():
    assert average_precision(np.array([1, 1, 0, 0]), np.array([0.9, 0.8, 0.2, 0.1])) == pytest.approx(1.0)
    # ordre : 1, 0, 1 → (1/2)·1 + (1/2)·(2/3)
    assert average_precision(np.array([1, 0, 1]), np.array([0.9, 0.5, 0.1])) == pytest.approx(0.5 + 1 / 3)


# ---------------------------------------------------------------------------
# Entraînement et modèle enregistré
# ---------------------------------------------------------------------------
def test_small_training_beats_constant_probability():
    r = train(n_products=80)
    assert 0 <= r.test["brier"] < r.baselines["constante"]["brier"]
    assert r.test["roc_auc"] > 0.8


def test_saved_model_returns_a_probability_between_0_and_1():
    assert MODEL_PATH.exists() and META_PATH.exists()
    model = DropModel()
    rising_then_promo = [100 + i * 0.2 for i in range(20)]
    for values in (rising_then_promo, [50.0] * 30, list(100 * np.cumprod(1 + np.full(30, -0.004)))):
        pred = model.predict([(START + timedelta(days=i), v) for i, v in enumerate(values)])
        assert 0.0 <= pred.probability <= 1.0
        assert pred.level == level_of(pred.probability)
        assert len(pred.reasons) == 3 and all(r["text"] for r in pred.reasons)


def test_downward_trend_gives_high_probability():
    values = list(np.round(120 * (1 - 0.004 * np.arange(40)), 2))
    pred = DropModel().predict([(START + timedelta(days=i), v) for i, v in enumerate(values)])
    assert pred.probability > 0.8 and pred.level == "FORTE"


def test_short_history_gives_no_probability():
    pred = DropModel().predict([(START + timedelta(days=i), 100.0) for i in range(5)])
    assert pred.probability is None and "historique trop court" in pred.reason


def test_reasons_are_readable_french():
    assert describe("pos_med30", 0.08) == "prix 8 % au-dessus de sa médiane sur 30 jours"
    assert describe("drops_30", 4) == "4 baisses de prix sur les 30 derniers jours"
    assert describe("dow", 4) == "aujourd'hui : vendredi"
    assert describe("days_since_drop", float("nan")) == "aucune baisse de prix récente"


# ---------------------------------------------------------------------------
# POST /ml/drop-probability
# ---------------------------------------------------------------------------
def test_drop_probability_route():
    resp = client.post("/ml/drop-probability", json={"history": _history([100 + (i % 3) for i in range(30)])})
    assert resp.status_code == 200
    body = resp.json()
    assert 0 <= body["probability"] <= 1
    assert body["horizon_days"] == 7 and body["drop_threshold_pct"] == 2
    assert body["level"] in {"FORTE", "MOYENNE", "FAIBLE"}
    assert len(body["reasons"]) == 3 and body["model_trained_at"]


def test_drop_probability_route_short_history_and_validation():
    body = client.post("/ml/drop-probability", json={"history": _history([10, 11])}).json()
    assert body["probability"] is None and body["reasons"] == []
    assert client.post("/ml/drop-probability", json={"history": []}).status_code == 422
