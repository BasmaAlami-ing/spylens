package com.spylens.scheduler;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.entity.ProductEvent.EventType;
import com.spylens.notification.AlertDispatcher;
import com.spylens.repository.ProductEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Compare le dernier snapshot au nouveau relevé et journalise les changements.
 */
@Service
public class ChangeDetector {

    private static final Logger log = LoggerFactory.getLogger(ChangeDetector.class);

    private final ProductEventRepository eventRepo;
    private final AlertDispatcher        alertDispatcher;

    public ChangeDetector(ProductEventRepository eventRepo, AlertDispatcher alertDispatcher) {
        this.eventRepo       = eventRepo;
        this.alertDispatcher = alertDispatcher;
    }

    /**
     * Détecte les changements entre l'ancien et le nouveau snapshot.
     * Enregistre les événements et les retourne.
     */
    public List<ProductEvent> detect(Product product,
                                     PriceSnapshot previous,
                                     PriceSnapshot current) {
        List<ProductEvent> events = new ArrayList<>();

        // ── Changement de prix ──────────────────────────────────────
        if (previous != null && current.getPrice() != null && previous.getPrice() != null) {
            int cmp = current.getPrice().compareTo(previous.getPrice());
            if (cmp < 0) {
                events.add(save(product, EventType.PRICE_DROP,
                        previous.getPrice(), current.getPrice()));
                log.info("Changement PRICE_DROP : {} → {} pour « {} »",
                        previous.getPrice(), current.getPrice(), product.getTitle());
            } else if (cmp > 0) {
                events.add(save(product, EventType.PRICE_RISE,
                        previous.getPrice(), current.getPrice()));
                log.info("Changement PRICE_RISE : {} → {} pour « {} »",
                        previous.getPrice(), current.getPrice(), product.getTitle());
            }
        }

        // ── Changement de stock ─────────────────────────────────────
        if (previous != null
                && previous.getInStock() != null
                && current.getInStock() != null
                && !previous.getInStock().equals(current.getInStock())) {

            EventType type = current.getInStock() ? EventType.BACK_IN_STOCK : EventType.OUT_OF_STOCK;
            events.add(save(product, type, null, null));
            log.info("Changement {} pour « {} »", type, product.getTitle());
        }

        // ── Premier relevé = nouveau produit ───────────────────────
        if (previous == null) {
            events.add(save(product, EventType.NEW_PRODUCT, null, current.getPrice()));
            log.info("Nouveau produit suivi : « {} »", product.getTitle());
        }

        return events;
    }

    private ProductEvent save(Product product, EventType type,
                               BigDecimal oldVal, BigDecimal newVal) {
        ProductEvent event = eventRepo.save(new ProductEvent(product, type, oldVal, newVal));
        alertDispatcher.dispatch(event);
        return event;
    }
}
