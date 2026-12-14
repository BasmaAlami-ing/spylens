package com.spylens.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/** US26 — les 4 indicateurs clés de l'utilisateur connecté. */
public record DashboardSummaryDto(
        @Schema(description = "Période des changements, en jours", example = "7")
        int periodDays,
        @Schema(description = "Produits suivis", example = "12")
        long followedProducts,
        @Schema(description = "Changements sur les produits suivis pendant la période "
                + "(hors PRICE_ANOMALY, qui qualifie un changement de prix déjà compté)", example = "9")
        long changes,
        @Schema(description = "Détail par type d'événement (y compris PRICE_ANOMALY)",
                example = "{\"PRICE_DROP\": 4, \"PRICE_RISE\": 2, \"OUT_OF_STOCK\": 1, \"BACK_IN_STOCK\": 2, \"PRICE_ANOMALY\": 1}")
        Map<String, Long> changesByType,
        @Schema(description = "Alertes actives", example = "5")
        long activeAlerts,
        @Schema(description = "Boutiques de la liste de l'utilisateur", example = "4")
        long stores,
        @Schema(description = "10 derniers changements de la période")
        List<RecentChange> recentChanges,
        @Schema(description = "Changements sur la période précédente de même durée (comparaison)", example = "6")
        long previousChanges,
        @Schema(description = "Produits ajoutés à la liste pendant la période", example = "2")
        long followedAdded,
        @Schema(description = "Changements par jour (fuseau Europe/Paris), du plus ancien au plus récent")
        List<DayCount> activity,
        @Schema(example = "2026-12-12T21:45:00Z")
        String generatedAt
) {
    public record DayCount(
            @Schema(example = "2026-12-12") String date,
            @Schema(example = "3")          long   changes) {}

    public record RecentChange(
            @Schema(example = "12")                     Long   productId,
            @Schema(example = "Chaise Scandinave Oak")  String productTitle,
            @Schema(example = "deco-shop.com")          String storeDomain,
            @Schema(description = "Image du produit, null si aucune") String image,
            @Schema(example = "PRICE_DROP")             String type,
            @Schema(example = "129.90")                 Double oldValue,
            @Schema(example = "99.90")                  Double newValue,
            @Schema(example = "2026-12-12T08:00:00Z")   String occurredAt) {}
}
