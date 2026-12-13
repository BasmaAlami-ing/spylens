package com.spylens.watchlist;

import com.spylens.entity.Alert;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.util.List;

public record FollowProductRequest(
        @NotBlank String url,
        String title,
        String image,
        Double price,
        String currency,
        Boolean inStock,
        @Schema(description = "Alertes email à créer pour ce produit. Absent : alertes par défaut "
                + "(baisse de prix, retour en stock, prix anormal) ; liste vide : aucune alerte.",
                example = "[\"PRICE_DROP\", \"BACK_IN_STOCK\"]")
        List<Alert.AlertType> alertTypes,
        @Schema(description = "Baisse minimale en % pour l'alerte de baisse de prix (absent : toute baisse)", example = "5")
        BigDecimal dropThreshold
) {
    /** Alertes créées quand l'utilisateur suit un produit sans rien préciser. */
    public static final List<Alert.AlertType> DEFAULT_ALERTS =
            List.of(Alert.AlertType.PRICE_DROP, Alert.AlertType.BACK_IN_STOCK, Alert.AlertType.PRICE_ANOMALY);

    /** Ancienne forme (sans alertes) : alertes par défaut. */
    public FollowProductRequest(String url, String title, String image, Double price, String currency, Boolean inStock) {
        this(url, title, image, price, currency, inStock, null, null);
    }
}
