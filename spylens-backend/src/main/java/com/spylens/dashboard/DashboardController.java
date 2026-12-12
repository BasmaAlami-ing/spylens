package com.spylens.dashboard;

import com.spylens.auth.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
@RequestMapping("/dashboard")
@Tag(name = "Dashboard", description = "Indicateurs du tableau de bord")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    @Operation(summary = "Vue d'ensemble : produits suivis, changements, alertes actives, boutiques")
    @ApiResponse(responseCode = "200", description = "Indicateurs de l'utilisateur connecté",
            content = @Content(schema = @Schema(implementation = DashboardSummaryDto.class), examples = @ExampleObject(value = """
                    {"periodDays": 7, "followedProducts": 12, "changes": 9,
                     "changesByType": {"PRICE_DROP": 4, "PRICE_RISE": 2, "OUT_OF_STOCK": 1, "BACK_IN_STOCK": 2, "PRICE_ANOMALY": 1},
                     "activeAlerts": 5, "stores": 4,
                     "recentChanges": [{"productId": 12, "productTitle": "Chaise Scandinave Oak", "storeDomain": "deco-shop.com",
                                        "type": "PRICE_DROP", "oldValue": 129.9, "newValue": 99.9,
                                        "occurredAt": "2026-12-12T08:00:00Z"}],
                     "generatedAt": "2026-12-12T21:45:00Z"}""")))
    @ApiResponse(responseCode = "400", description = "Période invalide",
            content = @Content(schema = @Schema(implementation = MessageResponse.class)))
    public ResponseEntity<DashboardSummaryDto> summary(
            @AuthenticationPrincipal UserDetails user,
            @Parameter(description = "Période des changements, en jours (1 à 365)", example = "7")
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(dashboardService.summary(user.getUsername(), days));
    }
}
