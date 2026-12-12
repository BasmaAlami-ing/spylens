"""US24 — prévision du prix (ARIMA) et route /ml/forecast."""
from __future__ import annotations

from datetime import date, timedelta

import numpy as np
import pandas as pd
from fastapi.testclient import TestClient

from spylens.api import app
from spylens.ml.forecast import HORIZON, forecast, forecast_series, to_daily

client = TestClient(app)
START = date(2026, 10, 1)


def _series(values) -> pd.Series:
    return pd.Series(list(values), index=pd.date_range(START, periods=len(values), freq="D"), dtype=float)


# ---------------------------------------------------------------------------
# Préparation des données
# ---------------------------------------------------------------------------
def test_irregular_snapshots_are_filled_day_by_day():
    s = to_daily([("2026-10-01T08:00:00Z", 100.0),
                  ("2026-10-04T09:00:00Z", 90.0),
                  ("2026-10-04T18:00:00Z", 89.0)],   # 2 relevés le même jour : le dernier compte
                 until="2026-10-06")
    assert list(s.values) == [100.0, 100.0, 100.0, 89.0, 89.0, 89.0]
    assert s.index[0].date() == START and s.index[-1].date() == date(2026, 10, 6)


# ---------------------------------------------------------------------------
# Prévision
# ---------------------------------------------------------------------------
def test_forecast_covers_the_next_7_consecutive_days():
    rng = np.random.default_rng(0)
    f = forecast_series(_series(100 * np.cumprod(1 + rng.normal(0, 0.01, 40))))
    assert f.method.startswith("ARIMA")
    assert len(f.points) == HORIZON == 7
    assert [p.day for p in f.points] == [f.last_date + timedelta(days=i) for i in range(1, 8)]
    assert all(p.lower <= p.price <= p.upper for p in f.points)


def test_short_history_falls_back_to_naive():
    f = forecast_series(_series([100, 101, 99, 100, 102]))
    assert f.method == "NAIVE"
    assert "historique trop court" in f.reason
    assert all(p.price == 102 for p in f.points)


def test_constant_price_gives_naive_forecast():
    f = forecast_series(_series([49.9] * 30))
    assert f.method == "NAIVE"
    assert f.reason == "prix constant sur toute la période"
    assert f.points[-1].price == 49.9


def test_trend_is_followed_better_than_naive():
    rng = np.random.default_rng(3)
    t = np.arange(67)
    full = 100 * (1 + 0.004 * t) * (1 + rng.normal(0, 0.003, len(t)))
    train, actual = full[:60], full[60:]

    f = forecast_series(_series(train))
    arima_mae = np.mean(np.abs(np.array([p.price for p in f.points]) - actual))
    naive_mae = np.mean(np.abs(f.naive - actual))
    assert f.method.endswith("+dérive")
    assert arima_mae < naive_mae


def test_naive_value_is_the_last_known_price():
    f = forecast([("2026-10-01", 120.0), ("2026-10-20", 110.0)], until="2026-10-25")
    assert f.naive == 110.0 and f.last_price == 110.0
    assert f.last_date == date(2026, 10, 25)


def test_absurd_forecasts_are_rejected():
    from spylens.ml.forecast import _plausible
    history = np.array([90.0, 100.0, 110.0])
    assert _plausible(np.array([95.0, 105.0]), history)
    assert not _plausible(np.array([95.0, 6461.0]), history)     # divergence
    assert not _plausible(np.array([0.0, 100.0]), history)       # prix à zéro
    assert not _plausible(np.array([np.nan, 100.0]), history)


def test_step_prices_are_not_pulled_back_to_their_average():
    # 45 jours à 130 €, puis 45 jours à 119 € : la prévision doit rester près de 119 €
    f = forecast_series(_series([130.0] * 45 + [119.0] * 45))
    assert all(abs(p.price - 119.0) < 3 for p in f.points)


def test_backtest_runs_and_reports_mae():
    from spylens.ml.backtest import report, run
    text = report(run(n_series=4, workers=2))
    assert "MAE (€)" in text and "ARIMA" in text and "Naïve" in text
    assert "J+7" in text


# ---------------------------------------------------------------------------
# POST /ml/forecast
# ---------------------------------------------------------------------------
def test_forecast_route_returns_7_days():
    history = [{"date": (START + timedelta(days=i)).isoformat(), "price": 100 + (i % 5)} for i in range(30)]
    resp = client.post("/ml/forecast", json={"history": history})
    assert resp.status_code == 200
    body = resp.json()
    assert body["horizon"] == 7 and len(body["points"]) == 7
    assert body["naive"] == history[-1]["price"]
    assert body["points"][0]["date"] == (START + timedelta(days=30)).isoformat()
    assert {"method", "last_price", "last_date", "history_days", "reason"} <= body.keys()


def test_forecast_route_validates_input():
    assert client.post("/ml/forecast", json={"history": []}).status_code == 422
    assert client.post("/ml/forecast", json={"history": [{"date": "2026-10-01", "price": -5}]}).status_code == 422
    assert client.post("/ml/forecast", json={"history": [{"date": "2026-10-01", "price": 5}], "horizon": 99}).status_code == 422
