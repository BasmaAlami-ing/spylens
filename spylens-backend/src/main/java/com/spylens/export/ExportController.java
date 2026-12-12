package com.spylens.export;

import com.spylens.auth.MessageResponse;
import com.spylens.entity.ProductEvent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/exports")
@Tag(name = "Export", description = "Export CSV pour Excel (US30)")
public class ExportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final ExportService exportService;

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping(value = "/prices.csv", produces = "text/csv")
    @Operation(summary = "Exporter les relevés de prix de mes produits suivis (CSV Excel)",
            description = "UTF-8 avec BOM, séparateur « ; », virgule décimale, dates jj/mm/aaaa hh:mm (heure de Paris). "
                    + "Filtres facultatifs : produit, boutique, période en jours (sans période : tout l'historique).")
    @ApiResponse(responseCode = "200", description = "Fichier spylens-prix-AAAA-MM-JJ.csv",
            content = @Content(mediaType = "text/csv", examples = @ExampleObject(value = """
                    Date;Produit;Boutique;Prix;Devise;Stock;URL
                    20/11/2026 09:00;Chaise Scandinave Oak;deco-shop.com;129,90;EUR;En stock;https://deco-shop.com/p/chaise
                    10/12/2026 09:00;Chaise Scandinave Oak;deco-shop.com;99,90;EUR;Rupture;https://deco-shop.com/p/chaise""")))
    @ApiResponse(responseCode = "400", description = "Période invalide",
            content = @Content(schema = @Schema(implementation = MessageResponse.class)))
    public ResponseEntity<byte[]> prices(
            @AuthenticationPrincipal UserDetails user,
            @Parameter(description = "Un seul produit") @RequestParam(required = false) Long productId,
            @Parameter(description = "Une seule boutique") @RequestParam(required = false) Long storeId,
            @Parameter(description = "Derniers jours (7, 30, 90…) ; vide = tout") @RequestParam(required = false) Integer days) {
        return file(exportService.prices(user.getUsername(), productId, storeId, days));
    }

    @GetMapping("/prices/count")
    @Operation(summary = "Nombre de relevés que l'export contiendra (mêmes filtres)")
    @ApiResponse(responseCode = "200", content = @Content(examples = @ExampleObject(value = "{\"rows\": 128}")))
    public ResponseEntity<Map<String, Long>> countPrices(
            @AuthenticationPrincipal UserDetails user,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Integer days) {
        return ResponseEntity.ok(Map.of("rows", exportService.countPrices(user.getUsername(), productId, storeId, days)));
    }

    @GetMapping(value = "/alerts.csv", produces = "text/csv")
    @Operation(summary = "Exporter l'historique des alertes (CSV Excel), avec les filtres de la page Historique")
    @ApiResponse(responseCode = "200", description = "Fichier spylens-alertes-AAAA-MM-JJ.csv",
            content = @Content(mediaType = "text/csv", examples = @ExampleObject(value = """
                    Date;Produit;Boutique;Type;Ancien prix;Nouveau prix;Variation (%);Devise;Canal;Envoyée
                    10/12/2026 09:00;Chaise Scandinave Oak;deco-shop.com;Baisse de prix;129,90;99,90;-23,1;EUR;Email;Oui""")))
    public ResponseEntity<byte[]> alerts(
            @AuthenticationPrincipal UserDetails user,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) ProductEvent.EventType type) {
        return file(exportService.alerts(user.getUsername(), productId, type));
    }

    private static ResponseEntity<byte[]> file(ExportService.ExportFile f) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(f.filename()).build().toString())
                .header("X-Row-Count", String.valueOf(f.rows()))
                .body(f.content());
    }
}
