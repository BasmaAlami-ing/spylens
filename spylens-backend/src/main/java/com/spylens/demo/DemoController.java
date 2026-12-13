package com.spylens.demo;

import com.spylens.auth.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/demo")
@Tag(name = "Démonstration", description = "Mode démonstration (soutenance) : boutiques fictives uniquement")
public class DemoController {

    private final DemoService demoService;
    private final DemoMarket  market;

    public DemoController(DemoService demoService, DemoMarket market) {
        this.demoService = demoService;
        this.market      = market;
    }

    @GetMapping("/status")
    @Operation(summary = "Le mode démonstration est-il activé ? (SPYLENS_DEMO) Et le marché vivant ? (SPYLENS_DEMO_MARKET)")
    public Map<String, Object> status() {
        return Map.of("enabled", demoService.isEnabled(), "demoDomainSuffix", DemoService.DEMO_DOMAIN_SUFFIX,
                "marketMinutes", market.minutes());
    }

    @PostMapping("/products/{productId}/price")
    @Operation(summary = "Simuler un changement de prix chez une boutique fictive",
            description = "Le prix suit le même chemin qu'un relevé réel : changements détectés, prix anormal, "
                    + "historique et emails d'alerte. Refusé pour les vraies boutiques.")
    @ApiResponse(responseCode = "200", description = "Relevé enregistré",
            content = @Content(schema = @Schema(implementation = DemoPriceResponse.class), examples = @ExampleObject(value = """
                    {"productId": 16, "title": "Casque Sony WH-1000XM5 Noir", "oldPrice": 319.99, "newPrice": 279.99,
                     "currency": "EUR", "inStock": true, "changed": true, "events": ["PRICE_DROP"], "alertsSent": 1}""")))
    @ApiResponse(responseCode = "400", description = "Produit d'une vraie boutique, ou prix invalide",
            content = @Content(schema = @Schema(implementation = MessageResponse.class)))
    @ApiResponse(responseCode = "404", description = "Mode démonstration désactivé, ou produit introuvable",
            content = @Content(schema = @Schema(implementation = MessageResponse.class)))
    public ResponseEntity<DemoPriceResponse> changePrice(@PathVariable Long productId, @RequestBody DemoPriceRequest req) {
        return ResponseEntity.ok(demoService.changePrice(productId, req));
    }
}
