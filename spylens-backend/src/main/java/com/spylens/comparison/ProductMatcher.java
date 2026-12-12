package com.spylens.comparison;

import com.spylens.entity.Product;

import java.util.Comparator;
import java.util.List;

/**
 * Rapproche des produits de boutiques différentes.
 *
 * <p>US21 : point d'extension. US22 : {@link SimilarityMatcher} calcule un score
 * de similarité à partir du nom et des attributs (contenance, taille, couleur).
 */
public interface ProductMatcher {

    /** Un produit apparié et son score de similarité (0 à 1). */
    record Match(Product product, double score) {}

    /** Score de similarité entre deux produits, de 0 (rien à voir) à 1 (identiques). */
    double score(Product a, Product b);

    /** Score à partir duquel deux produits sont appariés automatiquement. */
    double threshold();

    /** Candidats appariés automatiquement (score ≥ seuil), du plus proche au moins proche. */
    default List<Match> findEquivalents(Product reference, List<Product> candidates) {
        return candidates.stream()
                .filter(p -> !p.getId().equals(reference.getId()))
                .map(p -> new Match(p, score(reference, p)))
                .filter(m -> m.score() >= threshold())
                .sorted(Comparator.comparingDouble(Match::score).reversed())
                .toList();
    }
}
