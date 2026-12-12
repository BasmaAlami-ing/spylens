package com.spylens.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Variante d'un produit retournée par le service Python.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VariantOut(
        @JsonProperty("title")    String  title,
        @JsonProperty("price")    Double  price,
        @JsonProperty("sku")      String  sku,
        @JsonProperty("in_stock") Boolean inStock
) {}
