import { BrainCircuit, CalendarClock, Minus, TrendingDown, TrendingUp } from "lucide-react";
import { formatPrice, plural } from "../format";
import {
  DropProbability, Forecast, isNaive, levelInfo, methodLabel, percent, signedPct, trendInfo,
} from "../prediction";

// ---------------------------------------------------------------------------
// Carte « Prédiction » de la page Courbe de prix :
//   à gauche, le prix prévu à J+7 (ARIMA, US24) ; à droite, la probabilité de baisse (XGBoost, US25)
// ---------------------------------------------------------------------------

interface Props {
  forecast: Forecast | null;
  drop: DropProbability | null;
  forecastError: string;
  dropError: string;
  loading: boolean;
  currency: string;
  currentPrice: number | null;
}

export default function PredictionCard({ forecast, drop, forecastError, dropError, loading, currency, currentPrice }: Props) {
  return (
    <section className="card prediction" aria-busy={loading}>
      <div className="card__head">
        <h2 className="card__title"><BrainCircuit className="icon" size={17} aria-hidden /> Prédiction</h2>
        <span className="card__sub">7 prochains jours · calculée par le moteur Python à partir de l'historique</span>
      </div>
      <div className="prediction__grid">
        <ForecastBlock forecast={forecast} error={forecastError} loading={loading} currency={currency}
                       currentPrice={currentPrice} />
        <DropBlock drop={drop} error={dropError} loading={loading} />
      </div>
    </section>
  );
}

function ForecastBlock({ forecast, error, loading, currency, currentPrice }:
  { forecast: Forecast | null; error: string; loading: boolean; currency: string; currentPrice: number | null }) {
  const head = (
    <div className="prediction__label"><CalendarClock className="icon" size={15} aria-hidden /> Prix prévu à J+7</div>
  );
  if (!forecast) {
    return (
      <div className="prediction__block">
        {head}
        <p className="empty">{loading ? "Calcul de la prévision…" : `Prévision indisponible${error ? ` : ${error}` : "."}`}</p>
      </div>
    );
  }

  const last = forecast.points[forecast.points.length - 1];
  const trend = trendInfo(forecast.trend);
  const TrendIcon = forecast.trend === "BAISSE" ? TrendingDown : forecast.trend === "HAUSSE" ? TrendingUp : Minus;
  return (
    <div className="prediction__block">
      {head}
      <div className="prediction__value">
        <strong>{formatPrice(last?.price ?? forecast.naive, currency)}</strong>
        <span className={`chip chip--${trend.tone}`}><TrendIcon className="icon" size={13} aria-hidden /> {trend.label}</span>
      </div>
      <dl className="prediction__facts">
        <dt>Variation attendue</dt>
        <dd>{signedPct(forecast.expectedChangePct)} par rapport à {formatPrice(currentPrice ?? forecast.lastPrice, currency)}</dd>
        {last && !isNaive(forecast) && (
          <>
            <dt>Intervalle à 80 %</dt>
            <dd>{formatPrice(last.lower, currency)} – {formatPrice(last.upper, currency)}</dd>
          </>
        )}
        <dt>Modèle</dt>
        <dd>{methodLabel(forecast)} · {plural(forecast.historyDays, "jour")} d'historique</dd>
        {!isNaive(forecast) && (
          <>
            <dt>Prévision naïve</dt>
            <dd>{formatPrice(forecast.naive, currency)} <span className="muted">(le dernier prix, pour comparer)</span></dd>
          </>
        )}
      </dl>
      {forecast.reason && (
        <p className="prediction__note">Repli sur la prévision naïve : {forecast.reason}.</p>
      )}
    </div>
  );
}

function DropBlock({ drop, error, loading }: { drop: DropProbability | null; error: string; loading: boolean }) {
  const head = <div className="prediction__label">Probabilité de baisse</div>;
  if (!drop || drop.probability == null || !drop.level) {
    const why = drop?.reason ?? error;
    return (
      <div className="prediction__block">
        {head}
        <p className="empty">{loading && !drop ? "Calcul de la probabilité…" : `Probabilité indisponible${why ? ` : ${why}` : "."}`}</p>
      </div>
    );
  }

  const pct = percent(drop.probability);
  const level = levelInfo(drop.level);
  return (
    <div className="prediction__block">
      {head}
      <div className="prediction__value">
        <strong>{pct} %</strong>
        <span className={`chip chip--${level.tone}`}>{level.label}</span>
      </div>
      <div className={`prediction__bar prediction__bar--${level.tone}`} role="progressbar"
           aria-valuenow={pct} aria-valuemin={0} aria-valuemax={100} aria-label="Probabilité de baisse">
        <span style={{ width: `${pct}%` }} />
      </div>
      <p className="prediction__question">
        Chance que le prix baisse d'au moins {drop.dropThresholdPct.toLocaleString("fr-FR")} % dans
        les {drop.horizonDays} prochains jours (XGBoost).
      </p>
      {drop.reasons.length > 0 && (
        <>
          <div className="prediction__label prediction__label--small">Les 3 raisons principales</div>
          <ul className="prediction__reasons">
            {drop.reasons.map((r) => (
              <li key={r.feature}>
                <span className={r.effect === "HAUSSE" ? "prediction__up" : "prediction__down"}
                      title={r.effect === "HAUSSE" ? "augmente la probabilité" : "diminue la probabilité"}>
                  {r.effect === "HAUSSE" ? "▲" : "▼"}
                </span>
                <span>{r.text}</span>
              </li>
            ))}
          </ul>
          <p className="prediction__hint">▲ augmente la probabilité de baisse · ▼ la diminue</p>
        </>
      )}
    </div>
  );
}
