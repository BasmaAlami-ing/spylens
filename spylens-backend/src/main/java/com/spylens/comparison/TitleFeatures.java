package com.spylens.comparison;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * US22 — caractéristiques extraites d'un nom de produit :
 * mots significatifs + attributs (contenance / poids / stockage, taille, couleur).
 *
 * <pre>
 * "Crème Hydratante Bio 50 ml - Blanc"
 *   words      = [bio, creme, hydratante]
 *   quantities = {volume=50.0}
 *   colors     = [white]
 * </pre>
 */
public record TitleFeatures(
        List<String>        words,
        Map<String, Double> quantities,
        Set<String>         sizes,
        Set<String>         colors
) {

    // ── Dictionnaires ────────────────────────────────────────────────────
    private static final Set<String> STOPWORDS = Set.of(
            "de", "du", "des", "la", "le", "les", "l", "d", "un", "une", "et", "en", "pour", "avec", "a", "au", "aux",
            "the", "of", "and", "for", "with", "an", "in");

    private static final Map<String, String> COLORS = Map.ofEntries(
            Map.entry("noir", "black"),   Map.entry("noire", "black"),  Map.entry("black", "black"),
            Map.entry("blanc", "white"),  Map.entry("blanche", "white"), Map.entry("white", "white"),
            Map.entry("rouge", "red"),    Map.entry("red", "red"),
            Map.entry("bleu", "blue"),    Map.entry("bleue", "blue"),   Map.entry("blue", "blue"),
            Map.entry("vert", "green"),   Map.entry("verte", "green"),  Map.entry("green", "green"),
            Map.entry("gris", "grey"),    Map.entry("grise", "grey"),   Map.entry("grey", "grey"), Map.entry("gray", "grey"),
            Map.entry("jaune", "yellow"), Map.entry("yellow", "yellow"),
            Map.entry("rose", "pink"),    Map.entry("pink", "pink"),
            Map.entry("violet", "purple"), Map.entry("violette", "purple"), Map.entry("purple", "purple"),
            Map.entry("orange", "orange"),
            Map.entry("marron", "brown"), Map.entry("brown", "brown"),
            Map.entry("beige", "beige"),
            Map.entry("dore", "gold"),    Map.entry("doree", "gold"),   Map.entry("gold", "gold"),
            Map.entry("argent", "silver"), Map.entry("argente", "silver"), Map.entry("silver", "silver"));

    private static final Set<String> LETTER_SIZES = Set.of("xxs", "xs", "s", "m", "l", "xl", "xxl", "xxxl", "2xl", "3xl");

    /** unité → [dimension, facteur vers l'unité de base] */
    private static final Map<String, Object[]> UNITS = Map.ofEntries(
            Map.entry("ml", new Object[]{"volume", 1.0}),     Map.entry("cl", new Object[]{"volume", 10.0}),
            Map.entry("l",  new Object[]{"volume", 1000.0}),
            Map.entry("mg", new Object[]{"mass", 0.001}),     Map.entry("g",  new Object[]{"mass", 1.0}),
            Map.entry("kg", new Object[]{"mass", 1000.0}),
            Map.entry("mo", new Object[]{"storage", 0.001}),  Map.entry("mb", new Object[]{"storage", 0.001}),
            Map.entry("go", new Object[]{"storage", 1.0}),    Map.entry("gb", new Object[]{"storage", 1.0}),
            Map.entry("to", new Object[]{"storage", 1000.0}), Map.entry("tb", new Object[]{"storage", 1000.0}),
            Map.entry("mm", new Object[]{"length", 1.0}),     Map.entry("cm", new Object[]{"length", 10.0}),
            Map.entry("w",  new Object[]{"power", 1.0}),      Map.entry("mah", new Object[]{"battery", 1.0}));

    private static final Pattern QUANTITY = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(mah|ml|cl|mg|kg|mo|mb|go|gb|to|tb|mm|cm|l|g|w)(?![a-z])");
    private static final Pattern NUMERIC_SIZE = Pattern.compile("\\b(?:taille|size|pointure|eu|t)\\s*(\\d{2})\\b");

    // ── Extraction ───────────────────────────────────────────────────────
    public static TitleFeatures of(String title) {
        String text = stripAccents(title == null ? "" : title).toLowerCase(Locale.ROOT);

        // 1. Quantités (avant de retirer la ponctuation : « 1,5 l » doit rester 1.5)
        Map<String, Double> quantities = new HashMap<>();
        Matcher q = QUANTITY.matcher(text);
        while (q.find()) {
            Object[] unit = UNITS.get(q.group(2));
            double value = Double.parseDouble(q.group(1).replace(',', '.')) * (double) unit[1];
            quantities.putIfAbsent((String) unit[0], value);
        }
        text = QUANTITY.matcher(text).replaceAll(" ");

        // 2. Tailles numériques (« taille 42 », « EU 38 »)
        Set<String> sizes = new HashSet<>();
        Matcher s = NUMERIC_SIZE.matcher(text);
        while (s.find()) sizes.add(s.group(1));
        text = NUMERIC_SIZE.matcher(text).replaceAll(" ");

        // 3. Mots : tailles en lettres et couleurs deviennent des attributs
        Set<String> colors = new HashSet<>();
        List<String> words = new ArrayList<>();
        for (String w : normalize(text).split(" ")) {
            if (w.isEmpty() || STOPWORDS.contains(w)) continue;
            if (COLORS.containsKey(w))      colors.add(COLORS.get(w));
            else if (LETTER_SIZES.contains(w)) sizes.add(w);
            else words.add(w);
        }
        Collections.sort(words);
        return new TitleFeatures(List.copyOf(words), Map.copyOf(quantities), Set.copyOf(sizes), Set.copyOf(colors));
    }

    /** Minuscules, sans accents, ponctuation remplacée par des espaces. */
    public static String normalize(String title) {
        if (title == null) return "";
        return stripAccents(title).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim();
    }

    private static String stripAccents(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }
}
