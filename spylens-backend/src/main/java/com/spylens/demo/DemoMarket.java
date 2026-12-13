package com.spylens.demo;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.repository.AlertNotificationRepository;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.scheduler.WatchlistScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * « Marché vivant » (mode démonstration) : les boutiques fictives changent leurs prix d'elles-mêmes,
 * comme de vrais concurrents. Toutes les {@code spylens.demo.market-minutes} minutes, un produit d'une
 * boutique fictive baisse, monte, part en rupture ou revient en stock ; le changement suit le chemin
 * d'un vrai relevé, jusqu'aux emails d'alerte.
 *
 * <p>Désactivé par défaut ({@code SPYLENS_DEMO_MARKET=0}). Ne touche jamais les vraies boutiques.</p>
 */
@Component
public class DemoMarket {

    private static final Logger log = LoggerFactory.getLogger(DemoMarket.class);

    private final boolean                     demoEnabled;
    private final int                         minutes;
    private final ProductRepository           productRepo;
    private final PriceSnapshotRepository     snapshotRepo;
    private final AlertRepository             alertRepo;
    private final AlertNotificationRepository notificationRepo;
    private final WatchlistScheduler          scheduler;
    private final TransactionTemplate         tx;
    private final Random                      random = new Random();
    private volatile Instant                  last = Instant.now();

    public DemoMarket(@Value("${spylens.demo.enabled:false}") boolean demoEnabled,
                      @Value("${spylens.demo.market-minutes:0}") int minutes,
                      ProductRepository productRepo,
                      PriceSnapshotRepository snapshotRepo,
                      AlertRepository alertRepo,
                      AlertNotificationRepository notificationRepo,
                      WatchlistScheduler scheduler,
                      PlatformTransactionManager transactionManager) {
        this.demoEnabled      = demoEnabled;
        this.minutes          = minutes;
        this.productRepo      = productRepo;
        this.snapshotRepo     = snapshotRepo;
        this.alertRepo        = alertRepo;
        this.notificationRepo = notificationRepo;
        this.scheduler        = scheduler;
        this.tx               = new TransactionTemplate(transactionManager);
        if (isActive()) log.info("Marché vivant activé : un changement de prix toutes les {} min.", minutes);
    }

    public boolean isActive() {
        return demoEnabled && minutes > 0;
    }

    public int minutes() {
        return isActive() ? minutes : 0;
    }

    /** Vérifié chaque minute ; un changement toutes les {@code minutes} minutes. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void tick() {
        if (!isActive() || Duration.between(last, Instant.now()).toMinutes() < minutes) return;
        last = Instant.now();
        try {
            changeOnePrice().ifPresent(m -> log.info("Marché vivant : {}", m));
        } catch (Exception e) {
            log.error("Marché vivant : échec du changement de prix — {}", e.getMessage());
        }
    }

    /**
     * Un concurrent fictif change le prix ou le stock d'un produit.
     * @return description du changement, vide s'il n'y a aucun produit de démonstration
     */
    public Optional<String> changeOnePrice() {
        return tx.execute(status -> {
            List<Product> demo = productRepo.findByStore_DomainEndingWith(DemoService.DEMO_DOMAIN_SUFFIX);
            if (demo.isEmpty()) return Optional.<String>empty();
            // De préférence un produit qui a une alerte active : le changement produit alors un email
            List<Product> alerted = demo.stream().filter(p -> !alertRepo.findByProductIdAndActiveTrue(p.getId()).isEmpty()).toList();
            List<Product> pool = !alerted.isEmpty() && random.nextDouble() < 0.75 ? alerted : demo;
            Product product = pool.get(random.nextInt(pool.size()));

            PriceSnapshot last = snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId()).orElse(null);
            if (last == null) return Optional.<String>empty();
            double price = last.getPrice().doubleValue();
            boolean inStock = !Boolean.FALSE.equals(last.getInStock());
            double highest = snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId(), PageRequest.of(0, 30))
                    .stream().mapToDouble(s -> s.getPrice().doubleValue()).max().orElse(price);

            double newPrice = price;
            boolean newStock = inStock;
            double r = random.nextDouble();
            if (!inStock) {
                newStock = true;                                         // retour en stock, parfois moins cher
                if (r < 0.5) newPrice = pretty(price * (1 - 0.03 - random.nextDouble() * 0.07), price);
            } else if (r < 0.10) {
                newStock = false;                                        // rupture de stock
            } else if (r < 0.70 && price > highest * 0.65) {
                newPrice = pretty(price * (1 - 0.03 - random.nextDouble() * 0.12), price);   // baisse de 3 à 15 %
            } else {
                newPrice = pretty(price * (1 + 0.02 + random.nextDouble() * 0.06), price);   // hausse de 2 à 8 %
            }

            var reading = scheduler.recordReading(product, BigDecimal.valueOf(newPrice).setScale(2, RoundingMode.HALF_UP),
                    last.getCurrency(), newStock);
            List<Long> ids = reading.events().stream().map(e -> e.getId()).toList();
            long alerts = ids.isEmpty() ? 0 : notificationRepo.countByEventIdIn(ids);
            String stock = newStock == inStock ? "" : newStock ? ", retour en stock" : ", rupture de stock";
            return Optional.of(String.format(Locale.FRANCE, "%s · « %s » %.2f → %.2f %s%s · %d alerte(s) déclenchée(s)",
                    product.getStore().getDomain(), product.getTitle(), price, newPrice,
                    last.getCurrency() == null ? "" : last.getCurrency(), stock, alerts));
        });
    }

    /** Prix « commercial » (…,99 ou …,90), toujours différent de l'ancien. */
    static double pretty(double value, double old) {
        double p = value >= 20 ? Math.floor(value) + 0.99 : Math.floor(value) + 0.90;
        if (Math.abs(p - old) < 0.005) p = p > 1 ? p - 1 : p + 1;
        return Math.max(p, 0.90);
    }
}
