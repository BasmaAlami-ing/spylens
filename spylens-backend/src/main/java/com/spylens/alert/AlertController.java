package com.spylens.alert;

import com.spylens.auth.MessageResponse;
import com.spylens.entity.ProductEvent;
import com.spylens.notification.EmailNotifier;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/alerts")
@Tag(name = "Alerts", description = "Gestion des alertes de prix et de stock")
public class AlertController {

    private final AlertService        alertService;
    private final AlertHistoryService historyService;

    private final EmailNotifier       emailNotifier;

    public AlertController(AlertService alertService, AlertHistoryService historyService, EmailNotifier emailNotifier) {
        this.alertService   = alertService;
        this.historyService = historyService;
        this.emailNotifier  = emailNotifier;
    }

    @PostMapping("/test-email")
    @Operation(summary = "Envoyer un email de test à l'utilisateur connecté",
            description = "Même mise en page qu'une vraie alerte, sur un exemple de baisse de prix. "
                    + "Vérifie que l'envoi d'emails (MAIL_PASSWORD) fonctionne.")
    @ApiResponse(responseCode = "200", description = "Email envoyé",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Email de test envoyé à alice@example.com. Vérifiez votre boîte de réception (et le dossier Spam)."}""")))
    @ApiResponse(responseCode = "503", description = "Envoi non configuré ou refusé par le serveur SMTP",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "L'envoi d'emails n'est pas configuré : renseignez MAIL_PASSWORD dans le fichier .env, puis relancez « docker compose up -d »."}""")))
    public ResponseEntity<MessageResponse> testEmail(@AuthenticationPrincipal UserDetails user) {
        if (!emailNotifier.isConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new MessageResponse(
                    "L'envoi d'emails n'est pas configuré : renseignez MAIL_PASSWORD dans le fichier .env, "
                    + "puis relancez « docker compose up -d »."));
        }
        try {
            emailNotifier.sendTest(user.getUsername());
            return ResponseEntity.ok(new MessageResponse("Email de test envoyé à " + user.getUsername()
                    + ". Vérifiez votre boîte de réception (et le dossier Spam)."));
        } catch (Exception e) {
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) root = root.getCause();
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new MessageResponse(
                    "L'envoi a échoué : " + root.getMessage()
                    + ". Vérifiez MAIL_USERNAME et MAIL_PASSWORD (mot de passe d'application Gmail) dans .env."));
        }
    }

    @GetMapping("/history")
    @Operation(summary = "Historique des alertes déclenchées (plus récentes en premier)",
            description = "Filtres facultatifs par produit et par type d'événement ; chaque ligne donne l'ancien et le nouveau prix.")
    @ApiResponse(responseCode = "200", description = "Page de l'historique",
            content = @Content(schema = @Schema(implementation = AlertHistoryDto.class), examples = @ExampleObject(value = """
                    {"items": [{"id": 128, "triggeredAt": "2026-12-12T08:00:00Z", "productId": 12,
                                "productTitle": "Chaise Scandinave Oak", "storeDomain": "deco-shop.com",
                                "type": "PRICE_DROP", "channel": "EMAIL", "delivered": true,
                                "oldPrice": 129.9, "newPrice": 99.9, "changePct": -23.1, "currency": "EUR", "alertId": 5}],
                     "total": 1, "page": 0, "size": 50,
                     "products": [{"id": 12, "title": "Chaise Scandinave Oak", "storeDomain": "deco-shop.com"}],
                     "types": ["PRICE_DROP"]}""")))
    @ApiResponse(responseCode = "400", description = "Paramètre invalide (page, taille ou type)",
            content = @Content(schema = @Schema(implementation = MessageResponse.class)))
    public ResponseEntity<AlertHistoryDto> history(
            @AuthenticationPrincipal UserDetails user,
            @Parameter(description = "Filtrer sur un produit") @RequestParam(required = false) Long productId,
            @Parameter(description = "Filtrer sur un type (PRICE_DROP, OUT_OF_STOCK…)") @RequestParam(required = false) ProductEvent.EventType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(historyService.history(user.getUsername(), productId, type, page, size));
    }

    @PostMapping
    @Operation(summary = "Créer une alerte")
    public ResponseEntity<AlertDto> create(
            @AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody CreateAlertRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(alertService.create(user.getUsername(), req));
    }

    @GetMapping
    @Operation(summary = "Liste des alertes de l'utilisateur")
    public ResponseEntity<List<AlertDto>> list(
            @AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(alertService.list(user.getUsername()));
    }

    @PatchMapping("/{id}/activate")
    @Operation(summary = "Activer une alerte")
    public ResponseEntity<AlertDto> activate(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id) {
        return ResponseEntity.ok(alertService.toggle(user.getUsername(), id, true));
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Désactiver une alerte")
    public ResponseEntity<AlertDto> deactivate(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id) {
        return ResponseEntity.ok(alertService.toggle(user.getUsername(), id, false));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une alerte")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id) {
        alertService.delete(user.getUsername(), id);
        return ResponseEntity.noContent().build();
    }
}
