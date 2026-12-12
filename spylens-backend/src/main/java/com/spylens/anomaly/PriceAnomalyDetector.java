package com.spylens.anomaly;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * US23 — détection des prix anormaux (erreurs de prix, promotions inhabituelles).
 *
 * <h3>Méthode : z-score robuste (Iglewicz &amp; Hoaglin)</h3>
 * Sur les {@code window} derniers prix du produit :
 * <pre>
 *   médiane   = médiane des prix
 *   MAD       = médiane des |prix − médiane|
 *   z         = 0,6745 × (prix − médiane) / MAD
 * </pre>
 * Un prix est <b>anormal</b> si les trois conditions sont réunies :
 * <ol>
 *   <li>|z| ≥ {@code threshold} (3,5 par défaut) — ou, si le prix n'a jamais varié (MAD = 0),
 *       écart ≥ {@code flat-relative-deviation} (30 %) ;</li>
 *   <li>écart relatif à la médiane ≥ {@code min-relative-deviation} (10 %) : évite de signaler
 *       des variations de quelques centimes sur un prix très stable ;</li>
 *   <li>prix « rare » : moins de 2 relevés récents à ±2 % de ce prix. Un prix déjà vu plusieurs fois
 *       (promotion habituelle, nouveau tarif installé) n'est plus anormal.</li>
 * </ol>
 * Médiane et MAD résistent aux valeurs extrêmes : une ancienne erreur ×10 ne fausse pas le calcul.
 */
@Component
public class PriceAnomalyDetector {

    /** Constante qui rend le MAD comparable à un écart-type (loi normale). */
    private static final double MAD_TO_SIGMA = 0.6745;
    /** Un prix est « déjà vu » s'il est à ±2 % d'un relevé de l'historique… */
    private static final double SAME_PRICE_TOLERANCE = 0.02;
    /** …au moins 2 fois. */
    private static final int KNOWN_PRICE_OCCURRENCES = 2;

    public enum Direction { LOW, HIGH }

    public record Settings(double threshold, int window, int minHistory,
                           double minRelativeDeviation, double flatRelativeDeviation) {
        public static Settings defaults() { return new Settings(3.5, 30, 5, 0.10, 0.30); }
        public Settings withThreshold(double t) {
            return new Settings(t, window, minHistory, minRelativeDeviation, flatRelativeDeviation);
        }
    }

    /** Résultat pour un prix. {@code anomaly = false} si l'historique est trop court. */
    public record Verdict(boolean anomaly, Direction direction, double median,
                          double zScore, double deviationPct, String reason) {}

    private final Settings settings;

    @Autowired
    public PriceAnomalyDetector(
            @Value("${spylens.anomaly.threshold:3.5}")               double threshold,
            @Value("${spylens.anomaly.window:30}")                   int    window,
            @Value("${spylens.anomaly.min-history:5}")               int    minHistory,
            @Value("${spylens.anomaly.min-relative-deviation:0.10}") double minRelativeDeviation,
            @Value("${spylens.anomaly.flat-relative-deviation:0.30}") double flatRelativeDeviation) {
        this(new Settings(threshold, window, minHistory, minRelativeDeviation, flatRelativeDeviation));
    }

    public PriceAnomalyDetector(Settings settings) {
        this.settings = settings;
    }

    public Settings settings() { return settings; }

    /**
     * @param history prix précédents, du plus ancien au plus récent (seuls les {@code window} derniers servent)
     * @param price   nouveau prix à juger
     */
    public Verdict evaluate(List<Double> history, double price) {
        List<Double> recent = history.size() > settings.window()
                ? history.subList(history.size() - settings.window(), history.size())
                : history;
        if (recent.size() < settings.minHistory()) {
            return new Verdict(false, null, Double.NaN, 0, 0, "historique trop court");
        }

        double median = median(recent);
        double mad    = median(recent.stream().map(p -> Math.abs(p - median)).toList());
        double deviation = median == 0 ? 0 : (price - median) / median;
        Direction dir = price < median ? Direction.LOW : Direction.HIGH;
        double z = mad == 0
                ? (price == median ? 0 : Math.copySign(Double.POSITIVE_INFINITY, price - median))
                : MAD_TO_SIGMA * (price - median) / mad;

        boolean far = mad == 0
                ? Math.abs(deviation) >= settings.flatRelativeDeviation()
                : Math.abs(z) >= settings.threshold();
        if (!far) return new Verdict(false, dir, median, z, deviation * 100, "proche de l'historique");

        if (Math.abs(deviation) < settings.minRelativeDeviation()) {
            return new Verdict(false, dir, median, z, deviation * 100, "écart trop faible");
        }

        long seen = recent.stream()
                .filter(p -> Math.abs(p - price) <= SAME_PRICE_TOLERANCE * price)
                .count();
        if (seen >= KNOWN_PRICE_OCCURRENCES) {
            return new Verdict(false, dir, median, z, deviation * 100, "prix déjà observé récemment");
        }

        return new Verdict(true, dir, median, z, deviation * 100,
                dir == Direction.LOW ? "prix anormalement bas" : "prix anormalement haut");
    }

    /**
     * Juge chaque prix d'une série par rapport aux prix qui le précèdent.
     * @param prices série chronologique
     * @return verdict pour chaque index (même taille que la série)
     */
    public List<Verdict> scan(List<Double> prices) {
        List<Verdict> out = new ArrayList<>(prices.size());
        for (int i = 0; i < prices.size(); i++) {
            out.add(evaluate(prices.subList(0, i), prices.get(i)));
        }
        return out;
    }

    static double median(List<Double> values) {
        double[] v = values.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(v);
        int n = v.length;
        return n % 2 == 1 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2;
    }
}
