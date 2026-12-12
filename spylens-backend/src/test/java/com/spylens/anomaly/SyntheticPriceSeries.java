package com.spylens.anomaly;

import java.util.*;

/**
 * US23 — jeu de test étiqueté et reproductible (graine fixe) pour mesurer le détecteur.
 *
 * <p>200 produits × 60 relevés quotidiens. Comportements <b>normaux</b> (étiquette 0) :
 * <ul>
 *   <li>profil STABLE (40 %) : prix fixe ;</li>
 *   <li>profil BRUITÉ (40 %) : ±1 % chaque jour ;</li>
 *   <li>profil TENDANCE (20 %) : +0,3 %/jour avec ±0,5 % de bruit ;</li>
 *   <li>promotions habituelles (30 % des produits) : -10 % ou -15 % pendant 3 jours, tous les 14 jours ;</li>
 *   <li>changement de tarif durable (20 % des produits) : +20 % ou -15 % à partir d'un jour donné.</li>
 * </ul>
 * Anomalies <b>injectées</b> (étiquette 1), 0 à 2 par produit, après le 10ᵉ jour :
 * <ul>
 *   <li>ERREUR_X10 : prix × 10 pendant 1 jour (virgule oubliée) ;</li>
 *   <li>ERREUR_DIV10 : prix ÷ 10 pendant 1 jour ;</li>
 *   <li>PROMO_ECLAIR : -60 % pendant 1 ou 2 jours.</li>
 * </ul>
 */
public final class SyntheticPriceSeries {

    public enum Kind {
        NORMAL, PROMO, CHANGEMENT_TARIF, ERREUR_X10, ERREUR_DIV10, PROMO_ECLAIR;
        public boolean isAnomaly() { return ordinal() >= ERREUR_X10.ordinal(); }
    }

    public record Series(String profile, List<Double> prices, List<Kind> kinds) {}

    public static final int PRODUCTS = 200;
    public static final int DAYS     = 60;
    public static final long SEED    = 42L;

    private SyntheticPriceSeries() {}

    public static List<Series> generate() {
        Random rnd = new Random(SEED);
        List<Series> all = new ArrayList<>();
        for (int p = 0; p < PRODUCTS; p++) all.add(product(rnd));
        return all;
    }

    private static Series product(Random rnd) {
        double r = rnd.nextDouble();
        String profile = r < 0.4 ? "STABLE" : r < 0.8 ? "BRUITE" : "TENDANCE";
        double base = round(10 * Math.exp(rnd.nextDouble() * Math.log(50)));   // 10 € à 500 €

        Kind[] kinds = new Kind[DAYS];
        Arrays.fill(kinds, Kind.NORMAL);
        double[] factor = new double[DAYS];
        Arrays.fill(factor, 1.0);

        // Promotions habituelles : 3 jours tous les 14 jours
        if (rnd.nextDouble() < 0.30) {
            double discount = rnd.nextBoolean() ? 0.90 : 0.85;
            for (int start = 3 + rnd.nextInt(7); start < DAYS; start += 14) {
                for (int d = start; d < Math.min(start + 3, DAYS); d++) { factor[d] = discount; kinds[d] = Kind.PROMO; }
            }
        }

        // Changement de tarif durable
        int stepDay = -1;
        double stepFactor = 1.0;
        if (rnd.nextDouble() < 0.20) {
            stepDay = 20 + rnd.nextInt(25);
            stepFactor = rnd.nextBoolean() ? 1.20 : 0.85;
            for (int d = stepDay; d < DAYS; d++) factor[d] *= stepFactor;
            for (int d = stepDay; d < Math.min(stepDay + 2, DAYS); d++) {
                if (kinds[d] == Kind.NORMAL) kinds[d] = Kind.CHANGEMENT_TARIF;
            }
        }

        // Anomalies injectées (jours libres : pas de promo, pas autour du changement de tarif)
        int count = rnd.nextDouble() < 0.5 ? 1 : rnd.nextDouble() < 0.3 ? 2 : 0;
        for (int a = 0; a < count; a++) {
            Kind kind = Kind.values()[Kind.ERREUR_X10.ordinal() + rnd.nextInt(3)];
            int length = kind == Kind.PROMO_ECLAIR ? 1 + rnd.nextInt(2) : 1;
            for (int attempt = 0; attempt < 50; attempt++) {
                int d = 10 + rnd.nextInt(DAYS - 10 - length);
                if (!free(kinds, d, length, stepDay)) continue;
                double f = switch (kind) {
                    case ERREUR_X10   -> 10.0;
                    case ERREUR_DIV10 -> 0.1;
                    default           -> 0.4;
                };
                for (int i = d; i < d + length; i++) { factor[i] *= f; kinds[i] = kind; }
                break;
            }
        }

        List<Double> prices = new ArrayList<>(DAYS);
        for (int d = 0; d < DAYS; d++) {
            double p = switch (profile) {
                case "BRUITE"   -> base * (1 + rnd.nextGaussian() * 0.01);
                case "TENDANCE" -> base * (1 + 0.003 * d) * (1 + rnd.nextGaussian() * 0.005);
                default         -> base;
            };
            prices.add(round(p * factor[d]));
        }
        return new Series(profile, prices, List.of(kinds));
    }

    private static boolean free(Kind[] kinds, int start, int length, int stepDay) {
        for (int d = start - 1; d <= start + length; d++) {
            if (d < 0 || d >= kinds.length) continue;
            if (kinds[d] != Kind.NORMAL) return false;
            if (stepDay >= 0 && Math.abs(d - stepDay) <= 2) return false;
        }
        return true;
    }

    private static double round(double v) { return Math.round(v * 100) / 100.0; }
}
