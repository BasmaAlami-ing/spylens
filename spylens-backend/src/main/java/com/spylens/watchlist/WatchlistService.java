package com.spylens.watchlist;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.entity.Watchlist;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import com.spylens.repository.WatchlistRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlistRepo;
    private final ProductRepository   productRepo;
    private final StoreRepository     storeRepo;
    private final UserRepository      userRepo;

    public WatchlistService(WatchlistRepository watchlistRepo,
                            ProductRepository productRepo,
                            StoreRepository storeRepo,
                            UserRepository userRepo) {
        this.watchlistRepo = watchlistRepo;
        this.productRepo   = productRepo;
        this.storeRepo     = storeRepo;
        this.userRepo      = userRepo;
    }

    // ── Suivre un produit par URL ─────────────────────────────────────────
    @Transactional
    public WatchlistResponse followProduct(String email, FollowProductRequest req) {
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));

        // Trouver ou créer le produit
        Product product = productRepo.findByUrl(req.url()).orElseGet(() -> {
            // Trouver ou créer le store à partir du domaine
            String domain = extractDomain(req.url());
            Store store = storeRepo.findByDomain(domain).orElseGet(() -> {
                Store s = new Store(domain, Store.Platform.GENERIC);
                return storeRepo.save(s);
            });
            Product p = new Product(store, req.title() != null ? req.title() : req.url(), req.url());
            p.setImage(req.image());
            return productRepo.save(p);
        });

        // US20 — la boutique du produit rejoint la liste des boutiques de l'utilisateur
        Store store = product.getStore();
        if (watchlistRepo.findByUserIdAndStoreIdAndProductIsNull(user.getId(), store.getId()).isEmpty()) {
            watchlistRepo.save(new Watchlist(user, store));
        }

        // Vérifier si déjà suivi — pas de doublon
        if (watchlistRepo.existsByUserIdAndProductId(user.getId(), product.getId())) {
            return new WatchlistResponse(product.getId(), product.getTitle(), true, "Produit déjà suivi");
        }

        watchlistRepo.save(new Watchlist(user, product));
        return new WatchlistResponse(product.getId(), product.getTitle(), false, "Produit ajouté à la surveillance");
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
    private String extractDomain(String url) {
        try {
            String host = new java.net.URI(url).getHost();
            return host != null && host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception e) {
            return url;
        }
    }
}
