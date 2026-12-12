package com.spylens.alert;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** US29 — page de l'historique des alertes déclenchées. */
public record AlertHistoryDto(
        @Schema(description = "Alertes déclenchées, plus récentes en premier") List<Item> items,
        @Schema(description = "Nombre total avec les filtres", example = "37")  long total,
        @Schema(example = "0")                                                    int page,
        @Schema(example = "50")                                                   int size,
        @Schema(description = "Produits présents dans l'historique (valeurs du filtre)") List<ProductOption> products,
        @Schema(description = "Types présents dans l'historique (valeurs du filtre)", example = "[\"PRICE_DROP\", \"OUT_OF_STOCK\"]")
        List<String> types
) {
    public record Item(
            @Schema(example = "128")                          Long    id,
            @Schema(example = "2026-12-12T08:00:00Z")         String  triggeredAt,
            @Schema(example = "12")                           Long    productId,
            @Schema(example = "Chaise Scandinave Oak")        String  productTitle,
            @Schema(example = "deco-shop.com")                String  storeDomain,
            @Schema(example = "PRICE_DROP")                   String  type,
            @Schema(example = "EMAIL")                        String  channel,
            @Schema(description = "false si le canal n'est pas disponible (Telegram)") boolean delivered,
            @Schema(example = "129.90")                       Double  oldPrice,
            @Schema(example = "99.90")                        Double  newPrice,
            @Schema(description = "Variation en %", example = "-23.1") Double changePct,
            @Schema(example = "EUR")                          String  currency,
            @Schema(description = "Alerte d'origine (null si supprimée depuis)", example = "5") Long alertId) {}

    public record ProductOption(
            @Schema(example = "12")                    Long   id,
            @Schema(example = "Chaise Scandinave Oak") String title,
            @Schema(example = "deco-shop.com")         String storeDomain) {}
}
