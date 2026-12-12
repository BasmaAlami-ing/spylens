package com.spylens.extraction;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Corps de la requête envoyée au service Python.
 * POST /extract/product  ou  POST /extract/store
 */
public record ExtractionRequest(
        @JsonProperty("url")   String url,
        @JsonProperty("limit") Integer limit   // null pour /extract/product
) {
    /** Raccourci pour l'extraction d'un seul produit. */
    public static ExtractionRequest ofProduct(String url) {
        return new ExtractionRequest(url, null);
    }

    /** Raccourci pour l'extraction d'un catalogue (limit optionnel). */
    public static ExtractionRequest ofStore(String url, Integer limit) {
        return new ExtractionRequest(url, limit);
    }
}
