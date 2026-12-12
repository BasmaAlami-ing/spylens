package com.spylens.alert;

import io.swagger.v3.oas.annotations.Operation;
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

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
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
