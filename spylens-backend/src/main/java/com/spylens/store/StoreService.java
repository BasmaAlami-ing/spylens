package com.spylens.store;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.Store;
import com.spylens.entity.Watchlist;
import com.spylens.repository.StoreRepository;
import com.spylens.repository.WatchlistRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * US20 — boutiques concurrentes de l'utilisateur.
 * Une boutique suivie = une ligne de {@code watchlists} avec store_id renseigné
 * et product_id vide (structure prévue dès l'US06).
 */
@Service
public class StoreService {

    private final StoreRepository          storeRepo;
    private final WatchlistRepository      watchlistRepo;
    private final UserRepository           userRepo;
    private final StoreReachabilityChecker checker;

    public StoreService(StoreRepository storeRepo,
                        WatchlistRepository watchlistRepo,
                        UserRepository userRepo,
                        StoreReachabilityChecker checker) {
        this.storeRepo     = storeRepo;
        this.watchlistRepo = watchlistRepo;
        this.userRepo      = userRepo;
        this.checker       = checker;
    }

    // ── Ajouter une boutique ─────────────────────────────────────────────
    @Transactional
    public StoreDto add(String email, String rawUrl) {
        User user  = findUser(email);
        URI  url   = normalize(rawUrl);
        String domain = domainOf(url);

        storeRepo.findByDomain(domain)
                .flatMap(s -> watchlistRepo.findByUserIdAndStoreIdAndProductIsNull(user.getId(), s.getId()))
                .ifPresent(w -> {
                    throw new StoreException(HttpStatus.CONFLICT,
                            "Boutique déjà dans votre liste : " + domain);
                });

        StoreReachabilityChecker.Result check = checker.check(url);
        if (!check.reachable()) {
            throw new StoreException(HttpStatus.BAD_REQUEST,
                    "Site inaccessible : " + domain + " (" + check.reason() + ")");
        }

        Store store = storeRepo.findByDomain(domain)
                .orElseGet(() -> new Store(domain, check.platform()));
        if (check.platform() == Store.Platform.SHOPIFY) store.setPlatform(Store.Platform.SHOPIFY);
        store = storeRepo.save(store);

        return StoreDto.from(watchlistRepo.save(new Watchlist(user, store)));
    }

    // ── Lister les boutiques de l'utilisateur (plus récentes d'abord) ────
    @Transactional(readOnly = true)
    public List<StoreDto> list(String email) {
        User user = findUser(email);
        return watchlistRepo.findByUserIdAndStoreIsNotNullAndProductIsNull(user.getId()).stream()
                .sorted(Comparator.comparing(Watchlist::getAddedAt).reversed())
                .map(StoreDto::from)
                .toList();
    }

    // ── Retirer une boutique de la liste ─────────────────────────────────
    @Transactional
    public void remove(String email, Long storeId) {
        User user = findUser(email);
        Watchlist entry = watchlistRepo.findByUserIdAndStoreIdAndProductIsNull(user.getId(), storeId)
                .orElseThrow(() -> new StoreException(HttpStatus.NOT_FOUND,
                        "Boutique absente de votre liste : " + storeId));
        watchlistRepo.delete(entry);
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    /** Accepte "boutique.com", "www.boutique.com/collections/x" ou une URL complète. */
    static URI normalize(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (!s.matches("(?i)^https?://.*")) s = "https://" + s;
        try {
            URI uri = new URI(s);
            String host = uri.getHost();
            if (host == null || !(host.contains(".") || host.equalsIgnoreCase("localhost"))) {
                throw new IllegalArgumentException();
            }
            return new URI(uri.getScheme().toLowerCase(Locale.ROOT), null,
                    host.toLowerCase(Locale.ROOT), uri.getPort(), "/", null, null);
        } catch (Exception e) {
            throw new StoreException(HttpStatus.BAD_REQUEST, "URL invalide : " + raw);
        }
    }

    static String domainOf(URI url) {
        String host = url.getHost();
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    private User findUser(String email) {
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
    }
}
