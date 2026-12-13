package com.spylens.watchlist;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.config.BadRequestException;
import com.spylens.entity.Alert;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.entity.Watchlist;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import com.spylens.repository.WatchlistRepository;
import com.spylens.scheduler.ChangeDetector;
import com.spylens.scheduler.WatchlistScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class WatchlistService {

    private final WatchlistRepository     watchlistRepo;
    private final ProductRepository       productRepo;
    private final StoreRepository         storeRepo;
    private final UserRepository          userRepo;
    private final PriceSnapshotRepository snapshotRepo;
    private final WatchlistScheduler      scheduler;
    private final ChangeDetector          changeDetector;
    private final AlertRepository         alertRepo;

    public WatchlistService(WatchlistRepository watchlistRepo,
                            ProductRepository productRepo,
                            StoreRepository storeRepo,
                            UserRepository userRepo,
                            PriceSnapshotRepository snapshotRepo,
                            WatchlistScheduler scheduler,
                            ChangeDetector changeDetector,
                            AlertRepository alertRepo) {
        this.watchlistRepo  = watchlistRepo;
        this.productRepo    = productRepo;
        this.storeRepo      = storeRepo;
        this.userRepo       = userRepo;
        this.snapshotRepo   = snapshotRepo;
        this.scheduler      = scheduler;
        this.changeDetector = changeDetector;
        this.alertRepo      = alertRepo;
    }

    // ── Suivre un produit par URL ─────────────────────────────────────────
    @Transactional
    public WatchlistResponse followProduct(String email, FollowProductRequest req) {
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
        if (req.url().length() > URL_MAX) {
            throw new BadRequestException("Adresse de la page trop longue (" + URL_MAX + " caractères maximum).");
        }

        // Trouver ou créer le produit
        Product product = productRepo.findByUrl(req.url()).orElseGet(() -> {
            // Trouver ou créer le store à partir du domaine
            String domain = extractDomain(req.url());
            Store store = storeRepo.findByDomain(domain).orElseGet(() -> {
                Store s = new Store(domain, Store.Platform.GENERIC);
                return storeRepo.save(s);
            });
            Product p = new Product(store, productTitle(req), req.url());
            // Une image au lien démesuré n'empêche pas de suivre le produit
            p.setImage(req.image() != null && req.image().length() <= URL_MAX ? req.image() : null);
            return productRepo.save(p);
        });

        // US20 — la boutique du produit rejoint la liste des boutiques de l'utilisateur
        Store store = product.getStore();
        if (watchlistRepo.findByUserIdAndStoreIdAndProductIsNull(user.getId(), store.getId()).isEmpty()) {
            watchlistRepo.save(new Watchlist(user, store));
        }

        // Premier prix tout de suite, sans attendre la relecture automatique (toutes les heures).
        // Aussi pour un produit déjà suivi qui n'a encore aucun relevé.
        if (snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId()).isEmpty()) {
            recordFirstReading(product, req);
        }

        // Vérifier si déjà suivi — pas de doublon
        if (watchlistRepo.existsByUserIdAndProductId(user.getId(), product.getId())) {
            return new WatchlistResponse(product.getId(), product.getTitle(), true, "Produit déjà suivi");
        }

        watchlistRepo.save(new Watchlist(user, product));
        createAlerts(user, product, req);
        return new WatchlistResponse(product.getId(), product.getTitle(), false, "Produit ajouté à la surveillance");
    }

    /**
     * Alertes email du produit nouvellement suivi : celles demandées, sinon les alertes par défaut
     * (baisse de prix, retour en stock, prix anormal). Ainsi, les emails partent sans rien configurer.
     * Une alerte du même type déjà présente n'est pas recréée.
     */
    private void createAlerts(User user, Product product, FollowProductRequest req) {
        List<Alert.AlertType> types = req.alertTypes() != null ? req.alertTypes() : FollowProductRequest.DEFAULT_ALERTS;
        for (Alert.AlertType type : types.stream().distinct().toList()) {
            if (type == null || alertRepo.existsByUserIdAndProductIdAndType(user.getId(), product.getId(), type)) continue;
            var threshold = type == Alert.AlertType.PRICE_DROP && req.dropThreshold() != null
                    && req.dropThreshold().signum() > 0 ? req.dropThreshold() : null;
            alertRepo.save(new Alert(user, product, type, threshold, Alert.Channel.EMAIL));
        }
    }

    /**
     * Premier relevé d'un produit. D'abord la lecture par le serveur : c'est la même source que la
     * relecture horaire, donc les relevés suivants restent comparables. Si le site bloque le serveur
     * (Amazon, Fnac…), on garde le prix lu par l'extension dans le navigateur.
     * Dans les deux cas, l'événement « nouveau produit » est créé (ChangeDetector).
     */
    private void recordFirstReading(Product product, FollowProductRequest req) {
        if (scheduler.scanProduct(product)) return;

        Double price = req.price();
        if (price == null || !Double.isFinite(price) || price < 0 || price >= PRICE_MAX) return;
        PriceSnapshot saved = snapshotRepo.save(new PriceSnapshot(
                product,
                BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP),
                currencyCode(req.currency()),
                req.inStock()));
        changeDetector.detect(product, null, saved);
    }

    // ── Liste des produits suivis par l'utilisateur ───────────────────────
    @Transactional(readOnly = true)
    public List<WatchlistItemDto> getWatchlist(String email) {
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
        return watchlistRepo.findByUserId(user.getId()).stream()
                .filter(w -> w.getProduct() != null)
                .map(w -> new WatchlistItemDto(
                        w.getId(),
                        w.getProduct().getId(),
                        w.getProduct().getTitle(),
                        w.getProduct().getUrl(),
                        w.getProduct().getImage(),
                        w.getAddedAt().toString(),
                        w.getProduct().getStore().getDomain()))
                .toList();
    }

    // ── Arrêter le suivi ──────────────────────────────────────────────────
    @Transactional
    public void unfollow(String email, Long watchlistId) {
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
        Watchlist wl = watchlistRepo.findById(watchlistId)
                .orElseThrow(() -> new IllegalArgumentException("Entrée de surveillance introuvable"));
        if (!wl.getUser().getId().equals(user.getId()))
            throw new IllegalArgumentException("Non autorisé");
        watchlistRepo.delete(wl);
    }

    // ── Helper ────────────────────────────────────────────────────────────

    /** Colonnes products.title (255), products.url / image (2048), stores.domain (255). */
    static final int TITLE_MAX  = 255;
    static final int URL_MAX    = 2048;
    static final int DOMAIN_MAX = 255;
    /** price_snapshots.price : DECIMAL(12, 2). */
    static final double PRICE_MAX = 1e10;

    /** Titre lu sur la page (ou l'adresse à défaut), raccourci pour tenir dans la colonne. */
    static String productTitle(FollowProductRequest req) {
        String title = req.title() != null && !req.title().isBlank() ? req.title().strip() : req.url();
        return title.length() <= TITLE_MAX ? title : title.substring(0, TITLE_MAX - 1).stripTrailing() + "…";
    }

    /** Code devise sur 3 lettres (« EUR »), sinon null. */
    static String currencyCode(String currency) {
        if (currency == null) return null;
        String c = currency.strip();
        return c.matches("[A-Za-z]{3}") ? c.toUpperCase(Locale.ROOT) : null;
    }

    /** schéma://[utilisateur@]hôte… : l'hôte seul, sans dépendre du reste de l'adresse. */
    private static final Pattern HOST = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://(?:[^@/?#]*@)?([^/?#:]+)");

    /**
     * Domaine de la boutique (« fnac.com »). Lu avec une expression régulière plutôt que java.net.URI :
     * URI refuse les adresses qui contiennent des caractères comme « | » (Fnac), et l'ancien code
     * enregistrait alors l'adresse complète comme nom de boutique.
     */
    static String extractDomain(String url) {
        Matcher m = HOST.matcher(url.strip());
        String host = m.find() ? m.group(1).toLowerCase(Locale.ROOT) : url.strip();
        if (host.startsWith("www.")) host = host.substring(4);
        return host.length() <= DOMAIN_MAX ? host : host.substring(0, DOMAIN_MAX);
    }
}
