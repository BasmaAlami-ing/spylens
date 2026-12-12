package com.spylens.repository;

import com.spylens.entity.Watchlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WatchlistRepository extends JpaRepository<Watchlist, Long> {
    List<Watchlist> findByUserId(Long userId);
    boolean existsByUserIdAndProductId(Long userId, Long productId);
    boolean existsByUserIdAndStoreId(Long userId, Long storeId);
}
