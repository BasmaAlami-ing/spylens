package com.spylens.forecast;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** US25 — probabilité d'une baisse du prix d'au moins 2 % dans les 7 prochains jours. */
public record DropProbabilityDto(
        @Schema(example = "12")                     Long    productId,
        @Schema(description = "Entre 0 et 1 ; null si l'historique est trop court", example = "0.87")
                                                    Double  probability,
        @Schema(description = "FORTE (≥ 60 %), MOYENNE (30-60 %), FAIBLE (< 30 %)", example = "FORTE")
                                                    String  level,
        @Schema(example = "7")                      int     horizonDays,
        @Schema(description = "Baisse minimale considérée, en %", example = "2.0")
                                                    double  dropThresholdPct,
        @Schema(example = "45")                     int     historyDays,
        @Schema(description = "Pourquoi aucune probabilité n'est donnée", example = "null")
                                                    String  reason,
        @Schema(description = "Date d'entraînement du modèle", example = "2026-12-12T21:32:00Z")
                                                    String  modelTrainedAt,
        @Schema(description = "3 raisons principales (contributions SHAP)")
                                                    List<Reason> reasons
) {
    public record Reason(
            @Schema(example = "drops_30")                                       String feature,
            @Schema(example = "4 baisses de prix sur les 30 derniers jours")    String text,
            @Schema(description = "HAUSSE ou BAISSE : effet sur la probabilité", example = "HAUSSE") String effect) {}
}
