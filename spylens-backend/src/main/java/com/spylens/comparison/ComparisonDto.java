package com.spylens.comparison;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** US21 — tableau comparatif d'un produit entre les boutiques de l'utilisateur. */
public record ComparisonDto(
        @Schema(example = "12")                     Long    productId,
        @Schema(example = "Chaise Scandinave Oak")  String  title,
        @Schema(description = "Devise de référence (celle du produit demandé)", example = "EUR")
                                                    String  currency,
        @Schema(description = "Vrai si au moins une boutique affiche une autre devise")
                                                    boolean mixedCurrencies,
        @Schema(description = "Lignes triées : prix comparables croissants, autres devises, puis sans prix")
                                                    List<Row> rows
) {
    public record Row(
            @Schema(example = "15")                                   Long    productId,
            @Schema(example = "maison-nordique.fr")                   String  storeDomain,
            @Schema(example = "Chaise scandinave - Oak")              String  title,
            @Schema(example = "https://maison-nordique.fr/p/chaise")  String  url,
            @Schema(example = "99.90")                                Double  price,
            @Schema(example = "EUR")                                  String  currency,
            @Schema(example = "true")                                 Boolean inStock,
            @Schema(example = "2026-12-12T08:00:00Z")                 String  collectedAt,
            @Schema(description = "Produit demandé")                  boolean reference,
            @Schema(description = "Prix le plus bas (même devise)")   boolean cheapest,
            @Schema(description = "Devise différente : non comparée") boolean currencyDiffers,
            @Schema(description = "Score de similarité (0 à 1)", example = "1.0")
                                                                      double  matchScore,
            @Schema(description = "REFERENCE, AUTO (score ≥ seuil) ou CONFIRMED (confirmé à la main)",
                    example = "AUTO")                                 String  matchStatus
    ) {}
}
