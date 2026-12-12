package com.spylens.scheduler;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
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

    private void scanProduct(Product product) {
        try {
            ExtractionResponse resp = extractionClient.extractProduct(product.getUrl());

            if (resp.price() == null) {
                log.warn("Planificateur : prix null pour {}", product.getUrl());
                return;
            }

            BigDecimal price    = BigDecimal.valueOf(resp.price());
            String     currency = resp.currency();
            Boolean    inStock  = resp.inStock();

            // Enregistrer seulement si différent du dernier relevé
            Optional<PriceSnapshot> last =
                    snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId());

            boolean changed = last.isEmpty()
                    || last.get().getPrice().compareTo(price) != 0
                    || !Boolean.valueOf(inStock).equals(last.get().getInStock());

            PriceSnapshot previous = last.orElse(null);
            PriceSnapshot current  = new PriceSnapshot(product, price, currency, inStock);

            if (changed) {
                PriceSnapshot saved = snapshotRepo.save(current);
                changeDetector.detect(product, previous, saved);
                log.info("Planificateur : nouveau snapshot pour « {} » → {} {}",
                        product.getTitle(), price, currency);
            } else {
                log.debug("Planificateur : pas de changement pour « {} »", product.getTitle());
            }

        } catch (ExtractionException ex) {
            log.error("Planificateur : échec extraction pour {} — {}",
                    product.getUrl(), ex.getMessage());
        } catch (Exception ex) {
            log.error("Planificateur : erreur inattendue pour {} — {}",
                    product.getUrl(), ex.getMessage());
        }
    }
}
