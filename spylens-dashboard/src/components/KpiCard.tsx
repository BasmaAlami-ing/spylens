import { ReactNode } from "react";
import type { LucideIcon } from "lucide-react";

interface Props {
  label: string;
  value: number | null;
  hint?: ReactNode;
  icon: LucideIcon;
  /** Indicateur principal de la page, dans la couleur d'accent. */
  main?: boolean;
}

/** Une cellule du bandeau d'indicateurs. */
export default function KpiCard({ label, value, hint, icon: Icon, main }: Props) {
  return (
    <section className={`kpi${main ? " kpi--main" : ""}`} aria-label={label}>
      <div className="kpi__label"><Icon className="icon" size={16} strokeWidth={2} aria-hidden /> {label}</div>
      <div className="kpi__value">{value == null ? "—" : value.toLocaleString("fr-FR")}</div>
      <div className="kpi__hint">{hint}</div>
    </section>
  );
}
