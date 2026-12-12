package com.spylens.comparison;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.config.BadRequestException;
import com.spylens.config.ResourceNotFoundException;
import com.spylens.entity.Product;
import com.spylens.entity.ProductMatch;
import com.spylens.repository.ProductMatchRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.WatchlistRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * US22 — appariement automatique (score) + corrections manuelles de l'utilisateur.
 *
 * <ul>
 *   <li>AUTO      : score ≥ seuil → présent dans la comparaison ;</li>
 *   <li>SUGGESTED : score entre {@code suggestion-min} et le seuil → proposé à l'utilisateur ;</li>
 *   <li>CONFIRMED : confirmé à la main → présent dans la comparaison quel que soit le score ;</li>
 *   <li>REJECTED  : rejeté à la main → jamais dans la comparaison.</li>
 * </ul>
 */
@Service
public class MatchService {

    public enum MatchStatus { AUTO, SUGGESTED, CONFIRMED, REJECTED }

    public record Resolved(Product product, double score, MatchStatus status) {
        public boolean inComparison() {
            return status == MatchStatus.AUTO || status == MatchStatus.CONFIRMED;
        }
    }

    private final ProductRepository      productRepo;
    private final WatchlistRepository    watchlistRepo;
    private final UserRepository         userRepo;
    private final ProductMatchRepository matchRepo;
    private final ProductMatcher         matcher;
    private final double                 suggestionMin;

    public MatchService(ProductRepository productRepo,
                        WatchlistRepository watchlistRepo,
                        UserRepository userRepo,
                        ProductMatchRepository matchRepo,
                        ProductMatcher matcher,
                        @Value("${spylens.matching.suggestion-min:0.4}") double suggestionMin) {
        this.productRepo   = productRepo;
        this.watchlistRepo = watchlistRepo;
        this.userRepo      = userRepo;
        this.matchRepo     = matchRepo;
        this.matcher       = matcher;
        this.suggestionMin = suggestionMin;
    }

    // ── Calcul commun (comparaison + suggestions) ────────────────────────
    /**
     * Candidats = produits des boutiques de l'utilisateur (hors boutique du produit)
     * + produits qu'il a corrigés à la main. Triés du plus proche au moins proche.
     */
    public List<Resolved> resolve(User user, Product reference) {
        Long refStoreId = reference.getStore().getId();
        Set<Long> storeIds = watchlistRepo.findByUserIdAndStoreIsNotNullAndProductIsNull(user.getId()).stream()
                .map(w -> w.getStore().getId())
                .filter(id -> !id.equals(refStoreId))
                .collect(Collectors.toSet());

        Map<Long, Product> pool = new LinkedHashMap<>();
        if (!storeIds.isEmpty()) productRepo.findByStoreIdIn(storeIds).forEach(p -> pool.put(p.getId(), p));

        Map<Long, ProductMatch.Status> corrections = new HashMap<>();
        for (ProductMatch m : matchRepo.findForProduct(user.getId(), reference.getId())) {
            Product other = m.other(reference.getId());
            corrections.put(other.getId(), m.getStatus());
            pool.putIfAbsent(other.getId(), other);
        }
        pool.remove(reference.getId());

        List<Resolved> out = new ArrayList<>();
        for (Product p : pool.values()) {
            double score = matcher.score(reference, p);
            ProductMatch.Status manual = corrections.get(p.getId());
            MatchStatus status =
                    manual == ProductMatch.Status.CONFIRMED ? MatchStatus.CONFIRMED
                  : manual == ProductMatch.Status.REJECTED  ? MatchStatus.REJECTED
                  : score >= matcher.threshold()            ? MatchStatus.AUTO
                  : score >= suggestionMin                  ? MatchStatus.SUGGESTED
                  : null;
            if (status != null) out.add(new Resolved(p, score, status));
        }
        out.sort(Comparator.comparingDouble(Resolved::score).reversed());
        return out;
    }

    // ── Suggestions ──────────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<MatchDto> suggestions(String email, Long productId) {
        User user = findUser(email);
        Product reference = findProduct(productId);
        return resolve(user, reference).stream().map(MatchDto::from).toList();
    }

    // ── Corriger un appariement ──────────────────────────────────────────
    @Transactional
    public MatchDto correct(String email, Long productId, Long otherId, ProductMatch.Status status) {
        if (productId.equals(otherId)) {
            throw new BadRequestException("Un produit ne peut pas être apparié à lui-même.");
        }
        User user = findUser(email);
        Product reference = findProduct(productId);
        Product other = findProduct(otherId);

        ProductMatch match = findCorrection(user, reference, other)
                .orElseGet(() -> new ProductMatch(user, reference, other, status));
        match.setStatus(status);
        matchRepo.save(match);

        MatchStatus resolved = status == ProductMatch.Status.CONFIRMED ? MatchStatus.CONFIRMED : MatchStatus.REJECTED;
        return MatchDto.from(new Resolved(other, matcher.score(reference, other), resolved));
    }

    // ── Annuler une correction (retour au calcul automatique) ────────────
    @Transactional
    public void reset(String email, Long productId, Long otherId) {
        User user = findUser(email);
        Product reference = findProduct(productId);
        Product other = findProduct(otherId);
        ProductMatch match = findCorrection(user, reference, other)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune correction pour cette paire de produits."));
        matchRepo.delete(match);
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private Optional<ProductMatch> findCorrection(User user, Product a, Product b) {
        long low = Math.min(a.getId(), b.getId()), high = Math.max(a.getId(), b.getId());
        return matchRepo.findByUserIdAndProductAIdAndProductBId(user.getId(), low, high);
    }

    public User findUser(String email) {
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
    }

    public Product findProduct(Long id) {
        return productRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Produit introuvable : " + id));
    }
}
