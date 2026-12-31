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
           "where e.occurredAt >= :since and p.id in (" + FOLLOWED + ") order by e.occurredAt desc, e.id desc")
    List<ProductEvent> recentForUser(@Param("userId") Long userId, @Param("since") Instant since, Pageable page);

    /** Dates des changements (hors type exclu) depuis {@code since} : activité jour par jour. */
    @Query("select e.occurredAt from ProductEvent e " +
           "where e.occurredAt >= :since and e.type <> :excluded and e.product.id in (" + FOLLOWED + ")")
    List<Instant> changeTimesForUser(@Param("userId") Long userId, @Param("since") Instant since,
                                     @Param("excluded") ProductEvent.EventType excluded);

    /** Nombre de changements (hors type exclu) dans [from, to[ : comparaison avec la période précédente. */
    @Query("select count(e) from ProductEvent e " +
           "where e.occurredAt >= :from and e.occurredAt < :to and e.type <> :excluded and e.product.id in (" + FOLLOWED + ")")
    long countChangesForUser(@Param("userId") Long userId, @Param("from") Instant from, @Param("to") Instant to,
                             @Param("excluded") ProductEvent.EventType excluded);
}
