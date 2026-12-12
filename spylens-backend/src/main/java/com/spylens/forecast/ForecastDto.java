package com.spylens.forecast;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** US24 — prévision du prix d'un produit sur les prochains jours. */
public record ForecastDto(
        @Schema(example = "12")                     Long    productId,
        @Schema(example = "EUR")                    String  currency,
        @Schema(description = "Modèle retenu, ou NAIVE en cas de repli", example = "ARIMA(0,1,1)+dérive")
                                                    String  method,
        @Schema(example = "7")                      int     horizon,
        @Schema(description = "Dernier prix connu", example = "129.90")
                                                    double  lastPrice,
        @Schema(example = "2026-12-12")             String  lastDate,
        @Schema(description = "Prévision naïve (dernier prix connu)", example = "129.90")
                                                    double  naive,
        @Schema(description = "Jours d'historique utilisés", example = "45")
                                                    int     historyDays,
        @Schema(description = "Raison du repli sur la prévision naïve", example = "null")
                                                    String  reason,
        @Schema(description = "Variation attendue à J+horizon, en %", example = "-3.4")
                                                    double  expectedChangePct,
        @Schema(description = "BAISSE (< -1 %), HAUSSE (> +1 %) ou STABLE", example = "BAISSE")
                                                    String  trend,
        List<Point> points
) {
    public record Point(
            @Schema(example = "2026-12-13") String date,
            @Schema(example = "128.70")     double price,
            @Schema(description = "Borne basse de l'intervalle à 80 %", example = "125.10") double lower,
            @Schema(description = "Borne haute de l'intervalle à 80 %", example = "132.30") double upper) {}
}
