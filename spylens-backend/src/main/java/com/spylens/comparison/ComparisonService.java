package com.spylens.comparison;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.config.ResourceNotFoundException;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.WatchlistRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * US21 — compare le dernier prix d'un produit dans les boutiques de l'utilisateur.
 *
 * <ul>
 *   <li>Candidats : produits des boutiques de la liste de l'utilisateur (US20).</li>
 *   <li>Pas de conversion de devises : seuls les prix dans la devise du produit
 *       demandé sont comparés ; les autres sont signalés.</li>
 * </ul>
 */
@Service
public class ComparisonService {

    private final ProductRepository       productRepo;
    private final PriceSnapshotRepository snapshotRepo;
    private final WatchlistRepository     watchlistRepo;
    private final UserRepository          userRepo;
    private final ProductMatcher          matcher;

    public ComparisonService(ProductRepository productRepo,
                             PriceSnapshotRepository snapshotRepo,
                             WatchlistRepository watchlistRepo,
                             UserRepository userRepo,
                             ProductMatcher matcher) {
        this.productRepo   = productRepo;
        this.snapshotRepo  = snapshotRepo;
        this.watchlistRepo = watchlistRepo;
        this.userRepo      = userRepo;
        this.matcher       = matcher;
    }

    /** Ligne de travail avant calcul des indicateurs. */
    private record Line(Product product, PriceSnapshot last, boolean reference, double score) {
        String currency() { return last == null ? null : last.getCurrency(); }
        BigDecimal price() { return last == null ? null : last.getPrice(); }
    }

    @Transactional(readOnly = true)
    public ComparisonDto compare(String email, Long productId) {
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
        Product reference = productRepo.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Produit introuvable : " + productId));

        // Boutiques de l'utilisateur, hors boutique du produit demandé
        Long refStoreId = reference.getStore().getId();
        Set<Long> storeIds = watchlistRepo.findByUserIdAndStoreIsNotNullAndProductIsNull(user.getId()).stream()
                .map(w -> w.getStore().getId())
                .filter(id -> !id.equals(refStoreId))
                .collect(Collectors.toSet());

        List<Product> candidates = storeIds.isEmpty() ? List.of() : productRepo.findByStoreIdIn(storeIds);

        List<Line> lines = new ArrayList<>();
        lines.add(new Line(reference, latest(reference), true, 1.0));
        for (ProductMatcher.Match m : matcher.findEquivalents(reference, candidates)) {
            lines.add(new Line(m.product(), latest(m.product()), false, m.score()));
        }

        String refCurrency = referenceCurrency(lines);
        Function<Line, Boolean> differs = l ->
                l.currency() != null && refCurrency != null && !l.currency().equalsIgnoreCase(refCurrency);

        // Prix le plus bas parmi les lignes comparables (même devise, prix connu)
        List<Line> comparable = lines.stream()
                .filter(l -> l.price() != null && !differs.apply(l))
                .toList();
        BigDecimal best = comparable.size() < 2 ? null : comparable.stream()
                .map(Line::price)
                .min(Comparator.naturalOrder())
                .orElse(null);

        List<ComparisonDto.Row> rows = lines.stream()
                .sorted(Comparator
                        .comparingInt((Line l) -> l.price() == null ? 2 : differs.apply(l) ? 1 : 0)
                        .thenComparing(Line::price, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(l -> !l.reference()))
                .map(l -> new ComparisonDto.Row(
                        l.product().getId(),
                        l.product().getStore().getDomain(),
                        l.product().getTitle(),
                        l.product().getUrl(),
                        l.price() == null ? null : l.price().doubleValue(),
                        l.currency(),
                        l.last() == null ? null : l.last().getInStock(),
                        l.last() == null ? null : l.last().getCollectedAt().toString(),
                        l.reference(),
                        best != null && l.price() != null && !differs.apply(l) && l.price().compareTo(best) == 0,
                        differs.apply(l),
                        l.score()))
                .toList();

        boolean mixed = rows.stream().anyMatch(ComparisonDto.Row::currencyDiffers);
        return new ComparisonDto(reference.getId(), reference.getTitle(), refCurrency, mixed, rows);
    }

    private PriceSnapshot latest(Product p) {
        return snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(p.getId()).orElse(null);
    }

    /** Devise du produit demandé ; à défaut, la devise la plus fréquente. */
    private static String referenceCurrency(List<Line> lines) {
        String own = lines.get(0).currency();
        if (own != null) return own.toUpperCase(Locale.ROOT);
        return lines.stream()
                .map(Line::currency)
                .filter(Objects::nonNull)
                .map(c -> c.toUpperCase(Locale.ROOT))
                .collect(Collectors.groupingBy(c -> c, LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }
}
