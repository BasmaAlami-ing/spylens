package com.spylens.repository;

import com.spylens.entity.ProductEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ProductEventRepository extends JpaRepository<ProductEvent, Long> {
    List<ProductEvent> findByProductIdOrderByOccurredAtDesc(Long productId);
    List<ProductEvent> findTop50ByOrderByOccurredAtDesc();

    // ── US26 — événements sur les produits suivis par un utilisateur ─────
    String FOLLOWED = "select w.product.id from Watchlist w where w.user.id = :userId and w.product is not null";

    /** [type, nombre] depuis {@code since}. */
    @Query("select e.type, count(e) from ProductEvent e " +
           "where e.occurredAt >= :since and e.product.id in (" + FOLLOWED + ") group by e.type")
    List<Object[]> countByTypeForUser(@Param("userId") Long userId, @Param("since") Instant since);

    @Query("select e from ProductEvent e join fetch e.product p join fetch p.store " +
           "where e.occurredAt >= :since and p.id in (" + FOLLOWED + ") order by e.occurredAt desc")
    List<ProductEvent> recentForUser(@Param("userId") Long userId, @Param("since") Instant since, Pageable page);
}
