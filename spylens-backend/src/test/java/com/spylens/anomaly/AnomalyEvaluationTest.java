package com.spylens.anomaly;

import com.spylens.anomaly.PriceAnomalyDetector.Settings;
import com.spylens.anomaly.SyntheticPriceSeries.Kind;
import com.spylens.anomaly.SyntheticPriceSeries.Series;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * US23 — mesure des faux positifs sur un jeu de test étiqueté.
 * Les résultats sont reportés dans docs/ml/US23-detection-anomalies.md.
 * Le test échoue si, avec les réglages par défaut, le taux de faux positifs dépasse 5 %
 * ou si le rappel descend sous 90 %.
 */
class AnomalyEvaluationTest {

    record Metrics(int tp, int fp, int fn, int tn, Map<Kind, Integer> fpByKind, Map<Kind, Integer> fnByKind) {
        double precision() { return tp + fp == 0 ? 1 : (double) tp / (tp + fp); }
        double recall()    { return tp + fn == 0 ? 1 : (double) tp / (tp + fn); }
        double fpr()       { return fp + tn == 0 ? 0 : (double) fp / (fp + tn); }
        double f1()        { return 2 * precision() * recall() / (precision() + recall()); }
    }

    private static final List<Series> DATASET = SyntheticPriceSeries.generate();

    static Metrics evaluate(Settings settings) {
        PriceAnomalyDetector detector = new PriceAnomalyDetector(settings);
        int tp = 0, fp = 0, fn = 0, tn = 0;
        Map<Kind, Integer> fpByKind = new EnumMap<>(Kind.class), fnByKind = new EnumMap<>(Kind.class);
        for (Series s : DATASET) {
            List<PriceAnomalyDetector.Verdict> verdicts = detector.scan(s.prices());
            for (int i = settings.minHistory(); i < s.prices().size(); i++) {
                boolean actual = s.kinds().get(i).isAnomaly();
                boolean flagged = verdicts.get(i).anomaly();
                if (actual && flagged) tp++;
                else if (!actual && flagged) { fp++; fpByKind.merge(s.kinds().get(i), 1, Integer::sum); }
                else if (actual) { fn++; fnByKind.merge(s.kinds().get(i), 1, Integer::sum); }
                else tn++;
            }
        }
        return new Metrics(tp, fp, fn, tn, fpByKind, fnByKind);
    }

    @Test
    void default_settings_meet_the_targets() {
        Metrics m = evaluate(Settings.defaults());
        System.out.println(row("défaut (3,5 / 10 %)", m));
        System.out.println("  faux positifs par cause : " + m.fpByKind());
        System.out.println("  faux négatifs par type  : " + m.fnByKind());
        System.out.println("  faux positifs « NORMAL » par profil : " + normalFalsePositivesByProfile());

        assertThat(m.tp() + m.fn()).as("anomalies dans le jeu de test").isGreaterThan(100);
        assertThat(m.fpr()).as("taux de faux positifs").isLessThanOrEqualTo(0.05);
        assertThat(m.recall()).as("rappel").isGreaterThanOrEqualTo(0.90);
    }

    @Test
    void threshold_sweep_for_the_report() {
        System.out.println("| Seuil z | Écart min | VP | FP | FN | VN | Précision | Rappel | Taux FP | F1 |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|");
        for (double t : new double[]{2.5, 3.0, 3.5, 4.0, 5.0}) {
            System.out.println(row(String.format(Locale.FRANCE, "%.1f | 10 %%", t), evaluate(Settings.defaults().withThreshold(t))));
        }
        for (double minDev : new double[]{0.05, 0.20}) {
            Settings s = Settings.defaults();
            s = new Settings(s.threshold(), s.window(), s.minHistory(), minDev, s.flatRelativeDeviation());
            System.out.println(row(String.format(Locale.FRANCE, "3,5 | %.0f %%", minDev * 100), evaluate(s)));
        }

        // Plus le seuil est bas, plus il y a de faux positifs
        assertThat(evaluate(Settings.defaults().withThreshold(2.5)).fp())
                .isGreaterThanOrEqualTo(evaluate(Settings.defaults().withThreshold(5.0)).fp());
    }

    private static Map<String, Integer> normalFalsePositivesByProfile() {
        PriceAnomalyDetector detector = new PriceAnomalyDetector(Settings.defaults());
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (Series s : DATASET) {
            var verdicts = detector.scan(s.prices());
            for (int i = 0; i < verdicts.size(); i++) {
                if (!verdicts.get(i).anomaly() || s.kinds().get(i) != Kind.NORMAL) continue;
                String context = "autre";
                for (int back = 1; back <= 4 && i - back >= 0; back++) {
                    Kind k = s.kinds().get(i - back);
                    if (k != Kind.NORMAL) { context = "≤4 j après " + k; break; }
                }
                out.merge(s.profile() + " / " + context, 1, Integer::sum);
            }
        }
        return out;
    }

    private static String row(String label, Metrics m) {
        return String.format(Locale.FRANCE, "| %s | %d | %d | %d | %d | %.1f %% | %.1f %% | %.2f %% | %.3f |",
                label, m.tp(), m.fp(), m.fn(), m.tn(),
                m.precision() * 100, m.recall() * 100, m.fpr() * 100, m.f1());
    }
}
