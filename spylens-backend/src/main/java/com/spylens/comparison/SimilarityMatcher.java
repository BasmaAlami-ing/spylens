package com.spylens.comparison;

import com.spylens.entity.Product;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * US22 — appariement par similarité du nom et des attributs.
 *
 * <h3>Score (0 à 1)</h3>
 * <ol>
 *   <li><b>Nom</b> = moyenne de
 *     <ul>
 *       <li>mots en commun (Jaccard, ordre ignoré, faute de frappe d'une lettre tolérée
 *           sur les mots de 4 lettres et plus ; les nombres doivent être identiques) ;</li>
 *       <li>ressemblance lettre à lettre (Dice sur les paires de caractères).</li>
 *     </ul>
 *   </li>
 *   <li><b>Attributs</b> présents des deux côtés :
 *     <ul>
 *       <li>contenance / poids / stockage ou taille différents → score × 0,4 ;</li>
 *       <li>couleur différente → score × 0,6 ;</li>
 *       <li>attribut identique → +0,05 (plafonné à 1).</li>
 *     </ul>
 *   </li>
 * </ol>
 * Appariement automatique si score ≥ {@code spylens.matching.threshold} (0,75 par défaut).
 */
@Component
public class SimilarityMatcher implements ProductMatcher {

    private static final double QUANTITY_CONFLICT = 0.4;
    private static final double SIZE_CONFLICT     = 0.4;
    private static final double COLOR_CONFLICT    = 0.6;
    private static final double AGREEMENT_BONUS   = 0.05;

    private final double threshold;

    public SimilarityMatcher(@Value("${spylens.matching.threshold:0.75}") double threshold) {
        this.threshold = threshold;
    }

    @Override
    public double threshold() { return threshold; }

    @Override
    public double score(Product a, Product b) {
        return score(a.getTitle(), b.getTitle());
    }

    public double score(String titleA, String titleB) {
        TitleFeatures a = TitleFeatures.of(titleA);
        TitleFeatures b = TitleFeatures.of(titleB);
        if (a.words().isEmpty() || b.words().isEmpty()) return 0.0;

        double score = (softJaccard(a.words(), b.words()) + dice(String.join(" ", a.words()),
                                                                 String.join(" ", b.words()))) / 2;

        // Contenance, poids, stockage… (même dimension des deux côtés)
        for (var e : a.quantities().entrySet()) {
            Double other = b.quantities().get(e.getKey());
            if (other == null) continue;
            score = sameValue(e.getValue(), other) ? score + AGREEMENT_BONUS : score * QUANTITY_CONFLICT;
        }
        score = applySet(score, a.sizes(), b.sizes(), SIZE_CONFLICT);
        score = applySet(score, a.colors(), b.colors(), COLOR_CONFLICT);

        return round(Math.min(1.0, Math.max(0.0, score)));
    }

    // ── Composantes ──────────────────────────────────────────────────────
    private static double applySet(double score, Set<String> a, Set<String> b, double conflict) {
        if (a.isEmpty() || b.isEmpty()) return score;
        return a.equals(b) ? score + AGREEMENT_BONUS : score * conflict;
    }

    /** Jaccard où deux mots « proches » (1 lettre d'écart, 4 lettres et plus) comptent comme égaux. */
    static double softJaccard(List<String> a, List<String> b) {
        List<String> pool = new ArrayList<>(b);
        int common = 0;
        for (String w : a) {
            for (Iterator<String> it = pool.iterator(); it.hasNext(); ) {
                if (close(w, it.next())) { it.remove(); common++; break; }
            }
        }
        int union = a.size() + b.size() - common;
        return union == 0 ? 0 : (double) common / union;
    }

    private static boolean close(String x, String y) {
        if (x.equals(y)) return true;
        boolean alpha = x.chars().allMatch(Character::isLetter) && y.chars().allMatch(Character::isLetter);
        return alpha && Math.min(x.length(), y.length()) >= 4 && levenshtein(x, y) <= 1;
    }

    /** Coefficient de Dice sur les paires de caractères consécutifs. */
    static double dice(String x, String y) {
        if (x.equals(y)) return 1.0;
        if (x.length() < 2 || y.length() < 2) return 0.0;
        Map<String, Integer> bigrams = new HashMap<>();
        for (int i = 0; i < x.length() - 1; i++) bigrams.merge(x.substring(i, i + 2), 1, Integer::sum);
        int inter = 0;
        for (int i = 0; i < y.length() - 1; i++) {
            String bg = y.substring(i, i + 2);
            Integer c = bigrams.get(bg);
            if (c != null && c > 0) { inter++; bigrams.put(bg, c - 1); }
        }
        return 2.0 * inter / ((x.length() - 1) + (y.length() - 1));
    }

    private static int levenshtein(String x, String y) {
        int[] prev = new int[y.length() + 1], cur = new int[y.length() + 1];
        for (int j = 0; j <= y.length(); j++) prev[j] = j;
        for (int i = 1; i <= x.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= y.length(); j++) {
                int cost = x.charAt(i - 1) == y.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[y.length()];
    }

    private static boolean sameValue(double a, double b) {
        return Math.abs(a - b) <= 0.01 * Math.max(a, b);
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
