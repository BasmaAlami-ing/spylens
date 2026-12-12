package com.spylens.extraction;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/extract")
@Tag(name = "Extraction", description = "Extraction de produits via le service Python")
public class ExtractionController {

    private final ExtractionClient extractionClient;

    public ExtractionController(ExtractionClient extractionClient) {
        this.extractionClient = extractionClient;
    }

    public record ProductUrlRequest(@NotBlank String url) {}
    public record StoreUrlRequest(@NotBlank String url, Integer limit) {}

    @PostMapping("/product")
    @Operation(summary = "Extraire un produit depuis son URL")
    public ResponseEntity<ExtractionResponse> extractProduct(
            @Valid @RequestBody ProductUrlRequest req) {
        return ResponseEntity.ok(extractionClient.extractProduct(req.url()));
    }

    @PostMapping("/store")
    @Operation(summary = "Extraire le catalogue d'une boutique Shopify")
    public ResponseEntity<List<ExtractionResponse>> extractStore(
            @Valid @RequestBody StoreUrlRequest req) {
        return ResponseEntity.ok(extractionClient.extractStore(req.url(), req.limit()));
    }
}
