package com.spylens.comparison;

import com.spylens.auth.MessageResponse;
import com.spylens.entity.ProductMatch;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/products/{productId}/matches")
@Tag(name = "Matching", description = "Appariement des produits similaires entre boutiques")
public class MatchController {

    public record CorrectionRequest(
            @NotNull @Schema(description = "CONFIRMED (c'est le même produit) ou REJECTED (ce n'est pas le même)",
                             example = "REJECTED")
            ProductMatch.Status status) {}

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    @Operation(summary = "Produits similaires dans mes boutiques (score et statut)",
            description = """
                    AUTO : apparié automatiquement (score ≥ seuil) · SUGGESTED : proche mais sous le seuil ·
                    CONFIRMED / REJECTED : corrigé à la main. Trié du plus proche au moins proche.""")
    @ApiResponse(responseCode = "200", description = "Candidats à l'appariement",
            content = @Content(examples = @ExampleObject(value = """
                    [{"productId": 15, "storeDomain": "maison-nordique.fr", "title": "Chaise scandinave - Oak",
                      "url": "https://maison-nordique.fr/p/chaise", "score": 1.0, "status": "AUTO", "inComparison": true},
                     {"productId": 18, "storeDomain": "nordic-home.com", "title": "Chaise scandinave chêne",
                      "url": "https://nordic-home.com/products/chaise", "score": 0.62, "status": "SUGGESTED",
                      "inComparison": false}]""")))
    public ResponseEntity<List<MatchDto>> list(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long productId) {
        return ResponseEntity.ok(matchService.suggestions(user.getUsername(), productId));
    }

    @PutMapping("/{otherId}")
    @Operation(summary = "Corriger un appariement (confirmer ou rejeter)")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = "{\"status\": \"CONFIRMED\"}")))
    @ApiResponse(responseCode = "200", description = "Correction enregistrée",
            content = @Content(schema = @Schema(implementation = MatchDto.class), examples = @ExampleObject(value = """
                    {"productId": 18, "storeDomain": "nordic-home.com", "title": "Chaise scandinave chêne",
                     "url": "https://nordic-home.com/products/chaise", "score": 0.62, "status": "CONFIRMED",
                     "inComparison": true}""")))
    @ApiResponse(responseCode = "400", description = "Produit apparié à lui-même ou statut invalide",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Un produit ne peut pas être apparié à lui-même."}""")))
    public ResponseEntity<MatchDto> correct(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long productId,
            @PathVariable Long otherId,
            @Valid @RequestBody CorrectionRequest req) {
        return ResponseEntity.ok(matchService.correct(user.getUsername(), productId, otherId, req.status()));
    }

    @DeleteMapping("/{otherId}")
    @Operation(summary = "Annuler une correction (retour au calcul automatique)")
    @ApiResponse(responseCode = "204", description = "Correction supprimée")
    @ApiResponse(responseCode = "404", description = "Aucune correction pour cette paire",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Aucune correction pour cette paire de produits."}""")))
    public ResponseEntity<Void> reset(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long productId,
            @PathVariable Long otherId) {
        matchService.reset(user.getUsername(), productId, otherId);
        return ResponseEntity.noContent().build();
    }
}
