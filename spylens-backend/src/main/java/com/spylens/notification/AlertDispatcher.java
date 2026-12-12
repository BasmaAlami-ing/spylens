package com.spylens.notification;

import com.spylens.entity.Alert;
import com.spylens.entity.ProductEvent;
import com.spylens.repository.AlertRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Pour chaque événement détecté, vérifie quelles alertes correspondent
 * et déclenche la notification appropriée (email ou Telegram).
 */
@Service
public class AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AlertDispatcher.class);

    private final AlertRepository alertRepo;
    private final EmailNotifier   emailNotifier;

    public AlertDispatcher(AlertRepository alertRepo, EmailNotifier emailNotifier) {
        this.alertRepo     = alertRepo;
        this.emailNotifier = emailNotifier;
    }

    public void dispatch(ProductEvent event) {
        List<Alert> alerts = alertRepo.findByProductIdAndActiveTrue(
                event.getProduct().getId());

        for (Alert alert : alerts) {
            if (matches(alert, event)) {
                log.info("Alerte {} déclenchée pour {} via {}",
                        alert.getType(), event.getProduct().getTitle(), alert.getChannel());
                switch (alert.getChannel()) {
                    case EMAIL    -> emailNotifier.send(alert, event);
                    case TELEGRAM -> log.info("Telegram non encore implémenté (US18)");
                }
            }
        }
    }

    /**
     * L'alerte correspond si :
     * - le type d'événement correspond au type d'alerte
     * - pour PRICE_DROP : la baisse dépasse le seuil configuré (en %)
     */
    private boolean matches(Alert alert, ProductEvent event) {
        if (!alert.getType().name().equals(event.getType().name())) return false;

        // Vérification du seuil pour les baisses de prix
        if (event.getType() == ProductEvent.EventType.PRICE_DROP
                && alert.getThreshold() != null
                && event.getOldValue() != null
                && event.getNewValue() != null) {

            BigDecimal drop = event.getOldValue().subtract(event.getNewValue());
            BigDecimal pct  = drop.multiply(BigDecimal.valueOf(100))
                    .divide(event.getOldValue(), 2, java.math.RoundingMode.HALF_UP);
            return pct.compareTo(alert.getThreshold()) >= 0;
        }
        return true;
    }
}
