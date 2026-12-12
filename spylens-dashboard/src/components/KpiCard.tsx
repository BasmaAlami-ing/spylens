import { ReactNode } from "react";

interface Props {
  label: string;
  value: number | null;
  hint?: ReactNode;
  icon: string;
  tone: "blue" | "violet" | "amber" | "green";
}

export default function KpiCard({ label, value, hint, icon, tone }: Props) {
  return (
    <section className={`kpi kpi--${tone}`} aria-label={label}>
      <div className="kpi__head">
        <span className="kpi__label">{label}</span>
        <span className="kpi__icon" aria-hidden>{icon}</span>
      </div>
      <div className="kpi__value">{value == null ? "—" : value.toLocaleString("fr-FR")}</div>
      {hint && <div className="kpi__hint">{hint}</div>}
    </section>
  );
}
