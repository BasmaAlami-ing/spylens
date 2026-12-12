package com.spylens.export;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.config.BadRequestException;
import com.spylens.entity.AlertNotification;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.ProductEvent;
import com.spylens.repository.AlertNotificationRepository;
import com.spylens.repository.PriceSnapshotRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static com.spylens.export.ExcelCsv.*;

/**
 * US30 — export CSV (Excel) des relevés de prix et de l'historique des alertes,
 * avec les mêmes filtres que le dashboard.
 */
@Service
public class ExportService {

    public record ExportFile(String filename, byte[] content, int rows) {}

    private static final Map<ProductEvent.EventType, String> EVENT_LABELS = Map.of(
            ProductEvent.EventType.PRICE_DROP, "Baisse de prix",
            ProductEvent.EventType.PRICE_RISE, "Hausse de prix",
            ProductEvent.EventType.OUT_OF_STOCK, "Rupture de stock",
            ProductEvent.EventType.BACK_IN_STOCK, "Retour en stock",
            ProductEvent.EventType.NEW_PRODUCT, "Nouveau produit",
            ProductEvent.EventType.PRODUCT_REMOVED, "Produit retiré",
            ProductEvent.EventType.PRICE_ANOMALY, "Prix anormal");

    private final PriceSnapshotRepository     snapshotRepo;
    private final AlertNotificationRepository notificationRepo;
    private final UserRepository              userRepo;
    private final Clock                       clock = Clock.systemUTC();

    public ExportService(PriceSnapshotRepository snapshotRepo, AlertNotificationRepository notificationRepo,
                         UserRepository userRepo) {
        this.snapshotRepo     = snapshotRepo;
        this.notificationRepo = notificationRepo;
        this.userRepo         = userRepo;
    }

    // ── Relevés de prix ──────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public ExportFile prices(String email, Long productId, Long storeId, Integer days) {
        User user = findUser(email);
        List<PriceSnapshot> snaps = snapshotRepo.forExport(user.getId(), productId, storeId, since(days));

        ExcelCsv csv = new ExcelCsv().header("Date", "Produit", "Boutique", "Prix", "Devise", "Stock", "URL");
        for (PriceSnapshot s : snaps) {
            var p = s.getProduct();
            csv.row(date(s.getCollectedAt()), text(p.getTitle()), text(p.getStore().getDomain()),
                    number(s.getPrice(), 2), text(s.getCurrency()), text(stock(s.getInStock())), text(p.getUrl()));
        }
        return new ExportFile(filename("prix"), csv.toBytes(), csv.dataRows());
    }

    @Transactional(readOnly = true)
    public long countPrices(String email, Long productId, Long storeId, Integer days) {
        return snapshotRepo.countForExport(findUser(email).getId(), productId, storeId, since(days));
    }

    // ── Historique des alertes (US29) ────────────────────────────────────
    @Transactional(readOnly = true)
    public ExportFile alerts(String email, Long productId, ProductEvent.EventType type) {
        User user = findUser(email);
        List<AlertNotification> items = notificationRepo
                .history(user.getId(), productId, type, Pageable.unpaged()).getContent();

        ExcelCsv csv = new ExcelCsv().header("Date", "Produit", "Boutique", "Type", "Ancien prix", "Nouveau prix",
                "Variation (%)", "Devise", "Canal", "Envoyée");
        for (AlertNotification n : items) {
            var p = n.getProduct();
            Double pct = null;
            if (n.getOldValue() != null && n.getNewValue() != null && n.getOldValue().signum() != 0) {
                pct = (n.getNewValue().doubleValue() - n.getOldValue().doubleValue()) / n.getOldValue().doubleValue() * 100;
            }
            csv.row(date(n.getTriggeredAt()), text(p.getTitle()), text(p.getStore().getDomain()),
                    text(EVENT_LABELS.getOrDefault(n.getType(), n.getType().name())),
                    number(n.getOldValue(), 2), number(n.getNewValue(), 2), number(pct, 1),
                    text(n.getCurrency()), text(n.getChannel() == com.spylens.entity.Alert.Channel.EMAIL ? "Email" : "Telegram"),
                    text(n.isDelivered() ? "Oui" : "Non"));
        }
        return new ExportFile(filename("alertes"), csv.toBytes(), csv.dataRows());
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    /** null = tout l'historique. */
    private Instant since(Integer days) {
        if (days == null) return Instant.EPOCH;
        if (days < 1 || days > 3650) throw new BadRequestException("La période doit être comprise entre 1 et 3650 jours.");
        return Instant.now(clock).minus(days, ChronoUnit.DAYS);
    }

    private String filename(String kind) {
        return "spylens-" + kind + "-" + LocalDate.now(ZONE) + ".csv";
    }

    private static String stock(Boolean inStock) {
        return inStock == null ? "" : inStock ? "En stock" : "Rupture";
    }

    private User findUser(String email) {
        return userRepo.findByEmail(email).orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
    }
}
