package com.spylens.comparison;

import com.spylens.entity.Product;

import java.util.List;

/**
 * Trouve, parmi des produits candidats, ceux qui désignent le même article
 * que le produit de référence.
 *
 * <p>US21 : {@link ExactTitleMatcher} (noms identiques une fois nettoyés).
 * US22 remplacera cette règle par un appariement avec score de similarité.
 */
public interface ProductMatcher {

    /** Un produit apparié et son score de similarité (0 à 1). */
    record Match(Product product, double score) {}

    List<Match> findEquivalents(Product reference, List<Product> candidates);
}
