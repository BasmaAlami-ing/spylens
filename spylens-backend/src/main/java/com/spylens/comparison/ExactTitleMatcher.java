package com.spylens.comparison;

import com.spylens.entity.Product;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * US21 — deux produits sont équivalents si leurs noms sont identiques
 * sans tenir compte des majuscules, des accents ni de la ponctuation.
 * Exemple : « Chaise Scandinave – OAK ! » = « chaise scandinave oak ».
 */
@Component
public class ExactTitleMatcher implements ProductMatcher {

    @Override
    public List<Match> findEquivalents(Product reference, List<Product> candidates) {
        String key = normalize(reference.getTitle());
        if (key.isEmpty()) return List.of();
        return candidates.stream()
                .filter(p -> !p.getId().equals(reference.getId()))
                .filter(p -> key.equals(normalize(p.getTitle())))
                .map(p -> new Match(p, 1.0))
                .toList();
    }

    static String normalize(String title) {
        if (title == null) return "";
        String noAccents = Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return noAccents.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim();
    }
}
