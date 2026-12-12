package com.spylens.comparison;

import com.spylens.auth.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/products/{productId}/comparison")
@Tag(name = "Comparison", description = "Comparaison des prix entre boutiques")
public class ComparisonController {

    private final ComparisonService comparisonService;

    public ComparisonController(ComparisonService comparisonService) {
        this.comparisonService = comparisonService;
    }

    @GetMapping
    @Operation(summary = "Comparer le prix d'un produit entre mes boutiques",
            description = """
                    Cherche le même produit dans les boutiques de ma liste et renvoie le dernier prix relevé.
                    Le prix le plus bas est marqué `cheapest` ; les devises différentes sont signalées
                    (`currencyDiffers`) et ne sont pas comparées (pas de conversion).""")
    @ApiResponse(responseCode = "200", description = "Tableau comparatif",
            content = @Content(schema = @Schema(implementation = ComparisonDto.class), examples = @ExampleObject(value = """
                    {"productId": 12, "title": "Chaise Scandinave Oak", "currency": "EUR", "mixedCurrencies": true,
                     "rows": [
                       {"productId": 15, "storeDomain": "maison-nordique.fr", "title": "Chaise scandinave - Oak",
                        "url": "https://maison-nordique.fr/p/chaise", "price": 99.90, "currency": "EUR", "inStock": false,
                        "collectedAt": "2026-12-12T08:00:00Z", "reference": false, "cheapest": true,
                        "currencyDiffers": false, "matchScore": 1.0},
                       {"productId": 12, "storeDomain": "deco-shop.com", "title": "Chaise Scandinave Oak",
                        "url": "https://deco-shop.com/products/chaise", "price": 120.00, "currency": "EUR", "inStock": true,
                        "collectedAt": "2026-12-12T08:00:00Z", "reference": true, "cheapest": false,
                        "currencyDiffers": false, "matchScore": 1.0},
                       {"productId": 18, "storeDomain": "nordic-home.com", "title": "Chaise Scandinave OAK",
                        "url": "https://nordic-home.com/products/chaise", "price": 89.00, "currency": "USD", "inStock": true,
                        "collectedAt": "2026-12-12T08:00:00Z", "reference": false, "cheapest": false,
                        "currencyDiffers": true, "matchScore": 1.0}
                     ]}""")))
    @ApiResponse(responseCode = "404", description = "Produit introuvable",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Produit introuvable : 999"}""")))
    public ResponseEntity<ComparisonDto> compare(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long productId) {
        return ResponseEntity.ok(comparisonService.compare(user.getUsername(), productId));
    }
}
