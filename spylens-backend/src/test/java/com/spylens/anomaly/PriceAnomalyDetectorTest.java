package com.spylens.anomaly;

import com.spylens.anomaly.PriceAnomalyDetector.Direction;
import com.spylens.anomaly.PriceAnomalyDetector.Settings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** US23 — détecteur seul, sur des séries écrites à la main. */
class PriceAnomalyDetectorTest {

    private final PriceAnomalyDetector detector = new PriceAnomalyDetector(Settings.defaults());

    /** Prix autour de 100 € avec ±1 € de variation. */
    private static final List<Double> NOISY = List.of(
            100.0, 101.0, 99.0, 100.5, 99.5, 100.0, 101.5, 98.5, 100.0, 99.0,
            100.5, 101.0, 99.5, 100.0, 100.0);

    @Test
    void normal_variation_is_not_an_anomaly() {
        for (double p : List.of(98.0, 100.0, 102.0, 103.0)) {
            assertThat(detector.evaluate(NOISY, p).anomaly()).as("prix %s", p).isFalse();
        }
    }

    @Test
    void price_typo_x10_or_div10_is_an_anomaly() {
        var high = detector.evaluate(NOISY, 1000.0);
        assertThat(high.anomaly()).isTrue();
        assertThat(high.direction()).isEqualTo(Direction.HIGH);
        assertThat(high.median()).isEqualTo(100.0);
        assertThat(high.deviationPct()).isEqualTo(900.0);

        var low = detector.evaluate(NOISY, 10.0);
        assertThat(low.anomaly()).isTrue();
        assertThat(low.direction()).isEqualTo(Direction.LOW);
    }

    @Test
    void unusual_promotion_is_flagged() {
        assertThat(detector.evaluate(NOISY, 40.0).anomaly()).isTrue();   // -60 %
    }

    @Test
    void too_short_history_gives_no_verdict() {
        var v = detector.evaluate(List.of(100.0, 100.0, 100.0), 1000.0);
        assertThat(v.anomaly()).isFalse();
        assertThat(v.reason()).isEqualTo("historique trop court");
    }

    @Test
    void flat_price_uses_relative_deviation_only() {
        List<Double> flat = List.of(50.0, 50.0, 50.0, 50.0, 50.0, 50.0);
        assertThat(detector.evaluate(flat, 50.0).anomaly()).isFalse();
        assertThat(detector.evaluate(flat, 45.0).anomaly()).isFalse();   // -10 % : promo classique
        assertThat(detector.evaluate(flat, 30.0).anomaly()).isTrue();    // -40 %
    }

    @Test
    void small_change_on_very_stable_price_is_ignored() {
        List<Double> stable = List.of(20.00, 20.02, 19.98, 20.01, 19.99, 20.03, 19.97);
        // MAD = 0,02 € → z ≈ 34 (énorme) mais seulement +5 % : pas anormal
        assertThat(detector.evaluate(stable, 21.0).anomaly()).isFalse();
        assertThat(detector.evaluate(stable, 21.0).reason()).isEqualTo("écart trop faible");
    }

    @Test
    void price_seen_several_times_recently_is_not_an_anomaly() {
        List<Double> withPromos = new ArrayList<>(NOISY);
        withPromos.addAll(List.of(70.0, 70.0, 100.0, 100.0));    // promo déjà vue 2 fois
        assertThat(detector.evaluate(withPromos, 70.0).anomaly()).isFalse();
        assertThat(detector.evaluate(withPromos, 70.0).reason()).isEqualTo("prix déjà observé récemment");
    }

    @Test
    void new_price_level_stops_being_an_anomaly_after_two_days() {
        List<Double> series = new ArrayList<>(NOISY);
        series.addAll(List.of(130.0, 130.0, 130.0, 130.0));     // hausse durable de +30 %
        var verdicts = detector.scan(series);
        int start = NOISY.size();
        assertThat(verdicts.get(start).anomaly()).isTrue();
        assertThat(verdicts.get(start + 1).anomaly()).isTrue();
        assertThat(verdicts.get(start + 2).anomaly()).isFalse();
        assertThat(verdicts.get(start + 3).anomaly()).isFalse();
    }

    @Test
    void old_error_does_not_distort_the_history() {
        List<Double> series = new ArrayList<>(NOISY);
        series.add(1000.0);                                      // erreur passée
        series.addAll(List.of(100.0, 99.5, 100.5));
        assertThat(detector.evaluate(series, 101.0).anomaly()).isFalse();
        assertThat(detector.evaluate(series, 10.0).anomaly()).isTrue();
    }

    @Test
    void threshold_is_configurable() {
        // NOISY : médiane 100, MAD 0,5 → +12 % donne z ≈ 0,6745 × 12 / 0,5 ≈ 16
        // anormal avec le seuil 3,5, pas avec un seuil de 20
        assertThat(detector.evaluate(NOISY, 112.0).anomaly()).isTrue();
        assertThat(detector.evaluate(NOISY, 112.0).zScore()).isBetween(16.0, 16.5);
        var lenient = new PriceAnomalyDetector(Settings.defaults().withThreshold(20));
        assertThat(lenient.evaluate(NOISY, 112.0).anomaly()).isFalse();
    }

    @Test
    void only_the_last_window_prices_are_used() {
        List<Double> series = new ArrayList<>();
        for (int i = 0; i < 40; i++) series.add(200.0);           // ancien prix, hors fenêtre
        for (int i = 0; i < 30; i++) series.add(100.0 + (i % 3)); // 30 derniers relevés
        assertThat(detector.evaluate(series, 101.0).anomaly()).isFalse();
        assertThat(detector.evaluate(series, 101.0).median()).isEqualTo(101.0);
    }
}
