package com.spylens.repository;

import com.spylens.entity.PriceSnapshot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {
    List<PriceSnapshot> findByProductIdOrderByCollectedAtDesc(Long productId);
    /** US23 — les N derniers relevés (N = taille de la page). */
    List<PriceSnapshot> findByProductIdOrderByCollectedAtDesc(Long productId, Pageable page);
    List<PriceSnapshot> findByProductIdOrderByCollectedAtAsc(Long productId);

    // US30 — export CSV des relevés des produits suivis, avec les filtres du dashboard
    String EXPORT_WHERE = "where p.id in (select w.product.id from Watchlist w where w.user.id = :userId and w.product is not null) " +
                          "and (:productId is null or p.id = :productId) and (:storeId is null or st.id = :storeId) " +
                          "and s.collectedAt >= :from";

    @Query("select s from PriceSnapshot s join fetch s.product p join fetch p.store st " + EXPORT_WHERE +
           " order by p.title, st.domain, s.collectedAt")
    List<PriceSnapshot> forExport(@Param("userId") Long userId, @Param("productId") Long productId,
                                  @Param("storeId") Long storeId, @Param("from") Instant from);

    @Query("select count(s) from PriceSnapshot s join s.product p join p.store st " + EXPORT_WHERE)
    long countForExport(@Param("userId") Long userId, @Param("productId") Long productId,
                        @Param("storeId") Long storeId, @Param("from") Instant from);

    // US27 — courbe de prix sur une période
    List<PriceSnapshot> findByProductIdAndCollectedAtGreaterThanEqualOrderByCollectedAtAsc(Long productId, Instant from);
    Optional<PriceSnapshot> findTopByProductIdAndCollectedAtLessThanOrderByCollectedAtDesc(Long productId, Instant before);
    Optional<PriceSnapshot> findTopByProductIdOrderByCollectedAtDesc(Long productId);
}
