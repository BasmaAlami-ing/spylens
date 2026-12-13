package com.spylens.demo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Résultat d'un changement de prix simulé : ce que SpyLens a détecté et combien d'alertes sont parties. */
public record DemoPriceResponse(
        @Schema(example = "16")                                   Long         productId,
        @Schema(example = "Casque Sony WH-1000XM5 Noir")          String       title,
        @Schema(description = "Prix avant le changement", example = "319.99") Double oldPrice,
        @Schema(example = "279.99")                               Double       newPrice,
        @Schema(example = "EUR")                                  String       currency,
        @Schema(example = "true")                                 Boolean      inStock,
        @Schema(description = "Faux si le prix et le stock n'ont pas changé", example = "true") boolean changed,
        @Schema(description = "Changements détectés", example = "[\"PRICE_DROP\", \"PRICE_ANOMALY\"]") List<String> events,
        @Schema(description = "Alertes déclenchées (un email chacune)", example = "2") long alertsSent,
        @Schema(description = "Faux si l'envoi d'emails n'est pas configuré (MAIL_PASSWORD) : les alertes "
                + "sont seulement enregistrées dans l'historique", example = "true") boolean emailsEnabled
) {}
