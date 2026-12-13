package com.spylens.demo;

import com.spylens.config.BadRequestException;
import com.spylens.config.ResourceNotFoundException;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.notification.EmailNotifier;
import com.spylens.repository.AlertNotificationRepository;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.scheduler.WatchlistScheduler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

/**
 * Mode démonstration (soutenance) : simuler un changement de prix chez une boutique fictive.
 *
 * <p>Le nouveau prix suit exactement le chemin d'un relevé réel ({@link WatchlistScheduler#recordReading}) :
 * événements, prix anormal, historique des alertes et <b>vrais emails</b>. Seuls les produits des
 * boutiques fictives (domaines réservés {@code .example}) peuvent être modifiés, et le mode se coupe avec
 * {@code SPYLENS_DEMO=false}.</p>
 */
@Service
public class DemoService {

    static final String DEMO_DOMAIN_SUFFIX = ".example";

    private final boolean                     enabled;
    private final ProductRepository           productRepo;
    private final PriceSnapshotRepository     snapshotRepo;
    private final AlertNotificationRepository notificationRepo;
    private final WatchlistScheduler          scheduler;
    private final EmailNotifier               emailNotifier;

    public DemoService(@Value("${spylens.demo.enabled:false}") boolean enabled,
                       ProductRepository productRepo,
                       PriceSnapshotRepository snapshotRepo,
                       AlertNotificationRepository notificationRepo,
                       WatchlistScheduler scheduler,
                       EmailNotifier emailNotifier) {
        this.enabled          = enabled;
        this.productRepo      = productRepo;
        this.snapshotRepo     = snapshotRepo;
        this.notificationRepo = notificationRepo;
        this.scheduler        = scheduler;
        this.emailNotifier    = emailNotifier;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public static boolean isDemoDomain(String domain) {
        return domain != null && domain.toLowerCase(Locale.ROOT).endsWith(DEMO_DOMAIN_SUFFIX);
    }

    @Transactional
    public DemoPriceResponse changePrice(Long productId, DemoPriceRequest req) {
        if (!enabled) {
            throw new ResourceNotFoundException("Mode démonstration désactivé (SPYLENS_DEMO=false).");
        }
        Product product = productRepo.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Produit introuvable : " + productId));
        if (!isDemoDomain(product.getStore().getDomain())) {
            throw new BadRequestException(
                    "Seuls les produits des boutiques fictives de la démonstration peuvent être modifiés.");
        }
        if (req.price() == null || !Double.isFinite(req.price()) || req.price() <= 0 || req.price() >= 1e8) {
            throw new BadRequestException("Le prix doit être un nombre positif.");
        }

        PriceSnapshot last = snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(productId).orElse(null);
        String currency = last != null && last.getCurrency() != null ? last.getCurrency() : "EUR";
        Boolean inStock = req.inStock() != null ? req.inStock() : last != null ? last.getInStock() : Boolean.TRUE;
        BigDecimal price = BigDecimal.valueOf(req.price()).setScale(2, RoundingMode.HALF_UP);

        WatchlistScheduler.Reading reading = scheduler.recordReading(product, price, currency, inStock);
        List<Long> eventIds = reading.events().stream().map(ProductEvent::getId).toList();
        long alerts = eventIds.isEmpty() ? 0 : notificationRepo.countByEventIdIn(eventIds);

        return new DemoPriceResponse(
                product.getId(),
                product.getTitle(),
                last == null ? null : last.getPrice().doubleValue(),
                price.doubleValue(),
                currency,
                inStock,
                reading.changed(),
                reading.events().stream().map(e -> e.getType().name()).toList(),
                alerts,
                emailNotifier.isConfigured());
    }
}
