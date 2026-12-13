package com.spylens.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** US27 — courbe de prix d'un produit sur une période, prête à tracer. */
public record PriceChartDto(
        @Schema(example = "12")                                  Long   productId,
        @Schema(example = "Chaise Scandinave Oak")               String title,
        @Schema(example = "deco-shop.com")                       String storeDomain,
        @Schema(example = "https://deco-shop.com/p/chaise")      String url,
        @Schema(description = "Image du produit, null si aucune", example = "https://deco-shop.com/img/chaise.jpg") String image,
        @Schema(example = "EUR")                                 String currency,
        @Schema(example = "30")                                  int    days,
        @Schema(description = "Début de la période", example = "2026-11-12T21:00:00Z") String from,
        @Schema(description = "Fin de la période (maintenant)", example = "2026-12-12T21:00:00Z") String to,
        @Schema(description = "Prix au début de la période (dernier relevé avant), null si aucun", example = "129.90")
                                                                 Double startPrice,
        @Schema(description = "START (prix au début de la période), SNAPSHOT (relevé) puis NOW (dernier prix prolongé)")
                                                                 List<Point> points,
        @Schema(description = "Baisses de prix dans la période, de la plus ancienne à la plus récente")
                                                                 List<Drop> drops,
        @Schema(description = "null si aucun prix connu")         Stats stats
) {
    public record Point(
            @Schema(example = "2026-12-01T08:00:00Z") String  date,
            @Schema(example = "99.90")                double  price,
            @Schema(example = "true")                 Boolean inStock,
            @Schema(example = "SNAPSHOT")             String  kind) {}

    public record Drop(
            @Schema(example = "2026-12-01T08:00:00Z") String  date,
            @Schema(example = "129.90")               double  oldPrice,
            @Schema(example = "99.90")                double  newPrice,
            @Schema(description = "Variation en %", example = "-23.1") double pct,
            @Schema(description = "Dernière baisse de la période") boolean latest) {}

    public record Stats(
            @Schema(description = "Dernier prix connu", example = "99.90")              double current,
            @Schema(example = "99.90")                                                   double min,
            @Schema(example = "129.90")                                                  double max,
            @Schema(description = "Variation entre le début et la fin de la période, en %", example = "-23.1")
                                                                                         double changePct,
            @Schema(example = "1")                                                       int    dropCount) {}
}
