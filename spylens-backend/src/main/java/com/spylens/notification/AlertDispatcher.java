package com.spylens.notification;

import com.spylens.entity.Alert;
import com.spylens.entity.AlertNotification;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.ProductEvent;
import com.spylens.repository.AlertNotificationRepository;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.PriceSnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Pour chaque événement détecté, vérifie quelles alertes correspondent
 * et déclenche la notification appropriée (email ou Telegram).
 */
@Service
public class AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AlertDispatcher.class);

    private final AlertRepository             alertRepo;
    private final EmailNotifier               emailNotifier;
    private final AlertNotificationRepository notificationRepo;
    private final PriceSnapshotRepository     snapshotRepo;

    public AlertDispatcher(AlertRepository alertRepo, EmailNotifier emailNotifier,
                           AlertNotificationRepository notificationRepo,
                           PriceSnapshotRepository snapshotRepo) {
        this.alertRepo        = alertRepo;
        this.emailNotifier    = emailNotifier;
        this.notificationRepo = notificationRepo;
        this.snapshotRepo     = snapshotRepo;
    }

    public void dispatch(ProductEvent event) {
        List<Alert> alerts = alertRepo.findByProductIdAndActiveTrue(
                event.getProduct().getId());

        for (Alert alert : alerts) {
            if (!matches(alert, event)) continue;

            // US17/US29 : une seule notification par alerte et par changement
            if (event.getId() != null && notificationRepo.existsByAlertIdAndEventId(alert.getId(), event.getId())) {
                log.debug("Alerte {} déjà notifiée pour l'événement {}", alert.getId(), event.getId());
                continue;
            }

            log.info("Alerte {} déclenchée pour {} via {}",
                    alert.getType(), event.getProduct().getTitle(), alert.getChannel());
            boolean delivered = alert.getChannel() == Alert.Channel.EMAIL;
            record(alert, event, delivered);

            switch (alert.getChannel()) {
                case EMAIL    -> emailNotifier.send(alert, event);
                case TELEGRAM -> log.info("Telegram non encore implémenté (US18) : alerte enregistrée, non envoyée");
            }
        }
    }

    /**
     * US29 — enregistre l'alerte déclenchée dans l'historique.
     * Les ruptures et retours en stock n'ont pas de prix dans l'événement : on reprend le dernier
     * prix relevé (inchangé), pour que chaque ligne de l'historique montre un ancien et un nouveau prix.
     */
    private void record(Alert alert, ProductEvent event, boolean delivered) {
        Optional<PriceSnapshot> last = snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(event.getProduct().getId());
        BigDecimal oldValue = event.getOldValue();
        BigDecimal newValue = event.getNewValue();
        if (oldValue == null && newValue == null && last.isPresent()) {
            oldValue = last.get().getPrice();
            newValue = last.get().getPrice();
        }
        String currency = last.map(PriceSnapshot::getCurrency).orElse(null);
        notificationRepo.save(new AlertNotification(alert, event, delivered, oldValue, newValue, currency));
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
