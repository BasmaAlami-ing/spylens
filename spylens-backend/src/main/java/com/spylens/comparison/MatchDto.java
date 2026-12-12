package com.spylens.comparison;

import io.swagger.v3.oas.annotations.media.Schema;

/** US22 — un produit candidat à l'appariement, avec son score et son statut. */
public record MatchDto(
        @Schema(example = "18")                                       Long    productId,
        @Schema(example = "nordic-home.com")                          String  storeDomain,
        @Schema(example = "Chaise scandinave chêne")                  String  title,
        @Schema(example = "https://nordic-home.com/products/chaise")  String  url,
        @Schema(description = "Score de similarité (0 à 1)", example = "0.62")
                                                                      double  score,
        @Schema(description = "AUTO, SUGGESTED, CONFIRMED ou REJECTED", example = "SUGGESTED")
                                                                      String  status,
        @Schema(description = "Présent dans le tableau comparatif")  boolean inComparison
) {
    static MatchDto from(MatchService.Resolved r) {
        var p = r.product();
        return new MatchDto(p.getId(), p.getStore().getDomain(), p.getTitle(), p.getUrl(),
                r.score(), r.status().name(), r.inComparison());
    }
}
