package com.spylens.forecast;

import com.spylens.auth.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/products/{productId}/drop-probability")
@Tag(name = "Forecast", description = "Prévision du prix à court terme (ARIMA)")
public class DropProbabilityController {

    private final ForecastService forecastService;

    public DropProbabilityController(ForecastService forecastService) {
        this.forecastService = forecastService;
    }

    @GetMapping
    @Operation(summary = "Probabilité d'une baisse d'au moins 2 % dans les 7 prochains jours (XGBoost)",
            description = """
                    Modèle XGBoost entraîné sur 14 variables calculées à partir de l'historique (variations,
                    position par rapport au plus haut/bas, volatilité, baisses récentes, jour de la semaine).
                    Renvoie aussi les 3 raisons principales (contributions SHAP). `probability` vaut null si
                    l'historique fait moins de 14 jours (champ `reason`).""")
    @ApiResponse(responseCode = "200", description = "Probabilité de baisse",
            content = @Content(schema = @Schema(implementation = DropProbabilityDto.class), examples = @ExampleObject(value = """
                    {"productId": 12, "probability": 0.993, "level": "FORTE", "horizonDays": 7, "dropThresholdPct": 2.0,
                     "historyDays": 39, "reason": null, "modelTrainedAt": "2026-12-12T21:32:00Z",
                     "reasons": [
                       {"feature": "vol_30", "text": "variations quotidiennes de ±8,6 % sur 30 jours", "effect": "HAUSSE"},
                       {"feature": "pos_min30", "text": "prix 17,7 % au-dessus de son plus bas sur 30 jours", "effect": "HAUSSE"},
                       {"feature": "drops_30", "text": "4 baisses de prix sur les 30 derniers jours", "effect": "HAUSSE"}]}""")))
    @ApiResponse(responseCode = "404", description = "Produit introuvable ou sans relevé",
            content = @Content(schema = @Schema(implementation = MessageResponse.class)))
    @ApiResponse(responseCode = "503", description = "Service Python indisponible ou modèle non entraîné",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Service de prévision indisponible : service Python injoignable (Connection refused)"}""")))
    public ResponseEntity<DropProbabilityDto> dropProbability(@PathVariable Long productId) {
        return ResponseEntity.ok(forecastService.dropProbability(productId));
    }
}
