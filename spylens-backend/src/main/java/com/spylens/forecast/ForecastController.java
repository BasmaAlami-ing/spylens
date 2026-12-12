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
@RequestMapping("/products/{productId}/forecast")
@Tag(name = "Forecast", description = "Prévision du prix à court terme (ARIMA)")
public class ForecastController {

    private final ForecastService forecastService;

    public ForecastController(ForecastService forecastService) {
        this.forecastService = forecastService;
    }

    @GetMapping
    @Operation(summary = "Prévision du prix sur les 7 prochains jours",
            description = """
                    ARIMA choisi automatiquement (tests KPSS/ADF pour d, AIC pour p et q), comparé à la
                    prévision naïve (dernier prix connu). Repli sur la naïve si l'historique fait moins de
                    14 jours ou si aucun modèle n'est plausible (champ `reason`).""")
    @ApiResponse(responseCode = "200", description = "Prévision",
            content = @Content(schema = @Schema(implementation = ForecastDto.class), examples = @ExampleObject(value = """
                    {"productId": 12, "currency": "EUR", "method": "ARIMA(0,1,1)+dérive", "horizon": 7,
                     "lastPrice": 129.9, "lastDate": "2026-12-12", "naive": 129.9, "historyDays": 45, "reason": null,
                     "expectedChangePct": -3.4, "trend": "BAISSE",
                     "points": [{"date": "2026-12-13", "price": 129.2, "lower": 127.4, "upper": 131.0},
                                {"date": "2026-12-19", "price": 125.5, "lower": 120.1, "upper": 130.9}]}""")))
    @ApiResponse(responseCode = "404", description = "Produit introuvable ou sans relevé",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Aucun relevé de prix pour ce produit : impossible de prévoir."}""")))
    @ApiResponse(responseCode = "503", description = "Service Python de prévision indisponible",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Service de prévision indisponible : service Python injoignable (Connection refused)"}""")))
    public ResponseEntity<ForecastDto> forecast(@PathVariable Long productId) {
        return ResponseEntity.ok(forecastService.forecast(productId));
    }
}
