package com.spylens.demo;

import io.swagger.v3.oas.annotations.media.Schema;

/** Nouveau prix (et stock, facultatif) d'un produit d'une boutique fictive. */
public record DemoPriceRequest(
        @Schema(description = "Nouveau prix", example = "279.99") Double price,
        @Schema(description = "En stock ? (absent : inchangé)", example = "true") Boolean inStock
) {}
