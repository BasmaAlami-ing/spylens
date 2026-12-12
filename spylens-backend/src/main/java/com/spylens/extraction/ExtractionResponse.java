package com.spylens.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Produit normalisé retourné par le service Python.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ExtractionResponse(
        @JsonProperty("url")         String          url,
        @JsonProperty("title")       String          title,
        @JsonProperty("price")       Double          price,
        @JsonProperty("currency")    String          currency,
        @JsonProperty("in_stock")    Boolean         inStock,
        @JsonProperty("image")       String          image,
        @JsonProperty("vendor")      String          vendor,
        @JsonProperty("sku")         String          sku,
        @JsonProperty("variants")    List<VariantOut> variants,
        @JsonProperty("source")      String          source,
        @JsonProperty("scraped_at")  String          scrapedAt
) {}
