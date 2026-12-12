package com.spylens.store;

import com.spylens.auth.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/stores")
@Tag(name = "Stores", description = "Boutiques concurrentes suivies par l'utilisateur")
public class StoreController {

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @PostMapping
    @Operation(summary = "Ajouter une boutique concurrente",
            description = "Vérifie que le site répond (5 s max) et détecte Shopify avant d'enregistrer la boutique.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = "{\"url\": \"https://www.allbirds.com\"}")))
    @ApiResponse(responseCode = "201", description = "Boutique ajoutée",
            content = @Content(schema = @Schema(implementation = StoreDto.class), examples = @ExampleObject(value = """
                    {"id": 3, "domain": "allbirds.com", "url": "https://allbirds.com",
                     "platform": "SHOPIFY", "addedAt": "2026-12-12T20:15:30Z"}""")))
    @ApiResponse(responseCode = "400", description = "URL invalide ou site inaccessible",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Site inaccessible : boutique-fermee.com (domaine introuvable)"}""")))
    @ApiResponse(responseCode = "409", description = "Boutique déjà dans la liste",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Boutique déjà dans votre liste : allbirds.com"}""")))
    public ResponseEntity<StoreDto> add(
            @AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody AddStoreRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeService.add(user.getUsername(), req.url()));
    }

    @GetMapping
    @Operation(summary = "Liste de mes boutiques concurrentes (plus récentes d'abord)")
    @ApiResponse(responseCode = "200", description = "Liste des boutiques",
            content = @Content(examples = @ExampleObject(value = """
                    [{"id": 3, "domain": "allbirds.com", "url": "https://allbirds.com",
                      "platform": "SHOPIFY", "addedAt": "2026-12-12T20:15:30Z"}]""")))
    public ResponseEntity<List<StoreDto>> list(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(storeService.list(user.getUsername()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Retirer une boutique de ma liste")
    @ApiResponse(responseCode = "204", description = "Boutique retirée")
    @ApiResponse(responseCode = "404", description = "Boutique absente de la liste",
            content = @Content(schema = @Schema(implementation = MessageResponse.class), examples = @ExampleObject(value = """
                    {"message": "Boutique absente de votre liste : 42"}""")))
    public ResponseEntity<Void> remove(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id) {
        storeService.remove(user.getUsername(), id);
        return ResponseEntity.noContent().build();
    }
}
