// ---------------------------------------------------------------------------
// US25 — Probabilité de baisse du prix dans les 7 prochains jours (XGBoost)
// ---------------------------------------------------------------------------

export interface DropProbabilityData {
  probability: number | null;
  level: "FORTE" | "MOYENNE" | "FAIBLE" | null;
  horizonDays: number;
  dropThresholdPct: number;
  reason: string | null;
  reasons: { feature: string; text: string; effect: "HAUSSE" | "BAISSE" }[];
}

const LEVEL_LABEL = { FORTE: "forte", MOYENNE: "moyenne", FAIBLE: "faible" };

interface Props {
  data: DropProbabilityData | null;
  error?: string;
}

export default function DropProbability({ data, error }: Props) {
  if (!data) {
    return error ? <p className="forecast__meta" style={{ marginTop: 6 }}>{error}</p> : null;
  }
  if (data.probability == null || !data.level) {
    return (
      <p className="forecast__meta" style={{ marginTop: 6 }}>
        Probabilité de baisse indisponible : {data.reason}.
      </p>
    );
  }

  const pct = Math.round(data.probability * 100);
  return (
    <div className={`drop drop--${data.level.toLowerCase()}`}>
      <div className="drop__head">
        <span>
          Probabilité de baisse ({data.horizonDays} j)
          <span className="drop__hint" title={`Baisse d'au moins ${data.dropThresholdPct} % dans les ${data.horizonDays} prochains jours`}> ⓘ</span>
        </span>
        <strong className="drop__value">{pct} %</strong>
      </div>
      <div className="drop__bar" role="progressbar" aria-valuenow={pct} aria-valuemin={0} aria-valuemax={100}>
        <span style={{ width: `${pct}%` }} />
      </div>
      <div className="drop__level">Probabilité {LEVEL_LABEL[data.level]}</div>
      {data.reasons.length > 0 && (
        <ul className="drop__reasons">
          {data.reasons.map((r) => (
            <li key={r.feature}>
              <span className={r.effect === "HAUSSE" ? "drop__up" : "drop__down"}>
                {r.effect === "HAUSSE" ? "▲" : "▼"}
              </span>{" "}
              {r.text}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
