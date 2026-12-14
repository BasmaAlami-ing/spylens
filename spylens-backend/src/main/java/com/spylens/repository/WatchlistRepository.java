package com.spylens.repository;

import com.spylens.entity.Watchlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WatchlistRepository extends JpaRepository<Watchlist, Long> {
    List<Watchlist> findByUserId(Long userId);
    boolean existsByUserIdAndProductId(Long userId, Long productId);
    boolean existsByUserIdAndStoreId(Long userId, Long storeId);

    // US26 — indicateurs du dashboard
    long countByUserIdAndProductIsNotNull(Long userId);
    /** Produits suivis depuis {@code since} (nouveaux sur la période). */
    long countByUserIdAndProductIsNotNullAndAddedAtGreaterThanEqual(Long userId, java.time.Instant since);
    long countByUserIdAndStoreIsNotNullAndProductIsNull(Long userId);

    // US20 — boutiques suivies (store_id renseigné, product_id vide)
    List<Watchlist> findByUserIdAndStoreIsNotNullAndProductIsNull(Long userId);
    Optional<Watchlist> findByUserIdAndStoreIdAndProductIsNull(Long userId, Long storeId);
}
