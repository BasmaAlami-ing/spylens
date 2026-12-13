package com.spylens.scheduler;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.entity.Watchlist;
import com.spylens.extraction.ExtractionClient;
import com.spylens.extraction.ExtractionException;
import com.spylens.extraction.ExtractionResponse;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.WatchlistRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Passe chaque heure sur tous les produits suivis,
 * enregistre un instantané de prix et de stock.
 */
@Component
public class WatchlistScheduler {

    private static final Logger log = LoggerFactory.getLogger(WatchlistScheduler.class);

    private final WatchlistRepository      watchlistRepo;
    private final PriceSnapshotRepository  snapshotRepo;
    private final ExtractionClient         extractionClient;
    private final ChangeDetector           changeDetector;

    public WatchlistScheduler(WatchlistRepository watchlistRepo,
                              PriceSnapshotRepository snapshotRepo,
                              ExtractionClient extractionClient,
                              ChangeDetector changeDetector) {
        this.watchlistRepo    = watchlistRepo;
        this.snapshotRepo     = snapshotRepo;
        this.extractionClient = extractionClient;
        this.changeDetector   = changeDetector;
    }

    /**
     * Intervalle configurable via spylens.scheduler.interval-ms (défaut : 1h).
     * Chaque produit suivi est re-extrait ; un instantané est enregistré.
     * L'échec d'un produit ne bloque pas les suivants.
     */
    @Scheduled(fixedDelayString = "${spylens.scheduler.interval-ms:3600000}")
    @Transactional
    public void scanWatchedProducts() {
        List<Watchlist> entries = watchlistRepo.findAll().stream()
                .filter(w -> w.getProduct() != null)
                .toList();

        if (entries.isEmpty()) {
            log.debug("Planificateur : aucun produit suivi.");
            return;
        }

        log.info("Planificateur : scan de {} produit(s) suivi(s).", entries.size());

        // Dédoublonner par produit pour ne pas appeler le service Python plusieurs fois
        entries.stream()
                .map(Watchlist::getProduct)
                .distinct()
                .forEach(this::scanProduct);
    }

    /**
     * Relit la page du produit et enregistre un relevé si le prix ou le stock a changé.
     * Appelé toutes les heures, et au clic sur « Suivre » pour obtenir le premier prix tout de suite.
     *
     * @return {@code true} si la page a pu être lue (prix trouvé), {@code false} sinon
     */
    public boolean scanProduct(Product product) {
        try {
            ExtractionResponse resp = extractionClient.extractProduct(product.getUrl());

            if (resp == null || resp.price() == null) {
                log.warn("Planificateur : prix null pour {}", product.getUrl());
                return false;
            }

            // null pour le stock : le site ne l'indique pas (souvent Shopify)
            recordReading(product, BigDecimal.valueOf(resp.price()), resp.currency(), resp.inStock());
            return true;

        } catch (ExtractionException ex) {
            log.error("Planificateur : échec extraction pour {} — {}",
                    product.getUrl(), ex.getMessage());
        } catch (Exception ex) {
            log.error("Planificateur : erreur inattendue pour {} — {}",
                    product.getUrl(), ex.getMessage());
        }
        return false;
    }

    /** Résultat d'un relevé : enregistré ou non (rien n'a changé), et changements détectés. */
    public record Reading(boolean changed, PriceSnapshot previous, List<ProductEvent> events) {}

    /**
     * Enregistre un relevé s'il diffère du précédent, puis détecte les changements
     * (événements, prix anormal, alertes et emails). Utilisé par la relecture et par le mode démonstration.
     */
    public Reading recordReading(Product product, BigDecimal price, String currency, Boolean inStock) {
        Optional<PriceSnapshot> last = snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId());

        // Un stock inconnu (null) ne compte pas comme un changement : sinon chaque relecture
        // d'un site qui ne l'indique pas créerait un relevé. (Avant : NullPointerException.)
        boolean changed = last.isEmpty()
                || last.get().getPrice().compareTo(price) != 0
                || (inStock != null && !inStock.equals(last.get().getInStock()));

        PriceSnapshot previous = last.orElse(null);
        if (!changed) {
            log.debug("Planificateur : pas de changement pour « {} »", product.getTitle());
            return new Reading(false, previous, List.of());
        }
        PriceSnapshot saved = snapshotRepo.save(new PriceSnapshot(product, price, currency, inStock));
        List<ProductEvent> events = changeDetector.detect(product, previous, saved);
        log.info("Planificateur : nouveau snapshot pour « {} » → {} {}", product.getTitle(), price, currency);
        return new Reading(true, previous, events);
    }
}
