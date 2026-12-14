import { ReactNode } from "react";
import type { LucideIcon } from "lucide-react";

interface Props {
  label: string;
  value: number | null;
  hint?: ReactNode;
  icon: LucideIcon;
  tone: "blue" | "violet" | "amber" | "green";
  spark?: number[];
}

/** Mini-courbe (SVG) : tendance de la période, sans axes. */
export function Sparkline({ values }: { values: number[] }) {
  if (values.length < 2) return null;
  const max = Math.max(...values, 1);
  const w = 96, h = 32, step = w / (values.length - 1);
  const pts = values.map((v, i) => `${(i * step).toFixed(1)},${(h - 3 - (v / max) * (h - 6)).toFixed(1)}`);
  return (
    <svg className="spark" viewBox={`0 0 ${w} ${h}`} preserveAspectRatio="none" aria-hidden>
      <polyline points={`0,${h} ${pts.join(" ")} ${w},${h}`} fill="currentColor" opacity="0.12" stroke="none" />
      <polyline points={pts.join(" ")} fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" strokeLinecap="round" />
    </svg>
  );
}

export default function KpiCard({ label, value, hint, icon: Icon, tone, spark }: Props) {
  return (
    <section className={`kpi kpi--${tone}`} aria-label={label}>
      <div className="kpi__head">
        <span className="kpi__label">{label}</span>
        <span className="kpi__icon" aria-hidden><Icon className="icon" size={17} strokeWidth={2} /></span>
      </div>
      <div className="kpi__row">
        <div className="kpi__value">{value == null ? "—" : value.toLocaleString("fr-FR")}</div>
        {spark && <Sparkline values={spark} />}
      </div>
      <div className="kpi__hint">{hint}</div>
    </section>
  );
}
