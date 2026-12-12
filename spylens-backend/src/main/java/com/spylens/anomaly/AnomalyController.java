package com.spylens.anomaly;

import com.spylens.auth.MessageResponse;
import com.spylens.config.ResourceNotFoundException;
import com.spylens.entity.PriceSnapshot;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/products/{productId}/anomalies")
@Tag(name = "Anomalies", description = "Prix anormaux (erreurs, promotions inhabituelles)")
public class AnomalyController {

    public record AnomalyDto(
            @Schema(example = "2026-12-10T08:00:00Z") String date,
            @Schema(example = "12.99")                double price,
            @Schema(example = "EUR")                  String currency,
            @Schema(description = "Prix habituel (médiane des relevés précédents)", example = "129.90")
                                                      double median,
            @Schema(description = "Écart à la médiane en %", example = "-90.0")
                                                      double deviationPct,
            @Schema(example = "-58.4")                double zScore,
            @Schema(description = "LOW (anormalement bas) ou HIGH (anormalement haut)", example = "LOW")
                                                      String direction) {}

    public record AnomalyReport(
            Long productId,
            @Schema(description = "Paramètres utilisés (spylens.anomaly.*)")
            PriceAnomalyDetector.Settings settings,
            List<AnomalyDto> anomalies) {}

    private final PriceSnapshotRepository snapshotRepo;
    private final ProductRepository       productRepo;
    private final PriceAnomalyDetector    detector;

    public AnomalyController(PriceSnapshotRepository snapshotRepo,
                             ProductRepository productRepo,
                             PriceAnomalyDetector detector) {
        this.snapshotRepo = snapshotRepo;
        this.productRepo  = productRepo;
        this.detector     = detector;
    }

    @GetMapping
    @Operation(summary = "Prix anormaux dans l'historique d'un produit",
            description = """
                    Chaque relevé est comparé aux relevés qui le précèdent (z-score robuste : médiane et MAD).
                    Un prix est anormal si |z| ≥ seuil, si l'écart dépasse 10 % et s'il n'a pas déjà été vu
                    plusieurs fois récemment. Plus récents en premier.""")
    @ApiResponse(responseCode = "200", description = "Rapport d'anomalies",
            content = @Content(examples = @ExampleObject(value = """
                    {"productId": 12,
                     "settings": {"threshold": 3.5, "window": 30, "minHistory": 5,
                                  "minRelativeDeviation": 0.1, "flatRelativeDeviation": 0.3},
                     "anomalies": [{"date": "2026-12-10T08:00:00Z", "price": 12.99, "currency": "EUR",
                                    "median": 129.9, "deviationPct": -90.0, "zScore": -58.4, "direction": "LOW"}]}""")))
    @ApiResponse(responseCode = "404", description = "Produit introuvable",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Produit introuvable : 999"}""")))
    public ResponseEntity<AnomalyReport> list(@PathVariable Long productId) {
        if (!productRepo.existsById(productId)) {
            throw new ResourceNotFoundException("Produit introuvable : " + productId);
        }
        List<PriceSnapshot> snaps = snapshotRepo.findByProductIdOrderByCollectedAtAsc(productId);
        List<PriceAnomalyDetector.Verdict> verdicts =
                detector.scan(snaps.stream().map(s -> s.getPrice().doubleValue()).toList());

        List<AnomalyDto> out = new ArrayList<>();
        for (int i = snaps.size() - 1; i >= 0; i--) {
            var v = verdicts.get(i);
            if (!v.anomaly()) continue;
            var s = snaps.get(i);
            out.add(new AnomalyDto(s.getCollectedAt().toString(), s.getPrice().doubleValue(), s.getCurrency(),
                    round(v.median()), round(v.deviationPct()), round(v.zScore()), v.direction().name()));
        }
        return ResponseEntity.ok(new AnomalyReport(productId, detector.settings(), out));
    }

    private static double round(double v) {
        if (Double.isInfinite(v)) return v > 0 ? 999.0 : -999.0;   // MAD = 0 : z infini, borné pour le JSON
        return Math.round(v * 100) / 100.0;
    }
}
