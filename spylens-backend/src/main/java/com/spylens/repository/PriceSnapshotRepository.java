package com.spylens.repository;

import com.spylens.entity.PriceSnapshot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {
    List<PriceSnapshot> findByProductIdOrderByCollectedAtDesc(Long productId);
    /** US23 — les N derniers relevés (N = taille de la page). */
    List<PriceSnapshot> findByProductIdOrderByCollectedAtDesc(Long productId, Pageable page);
    List<PriceSnapshot> findByProductIdOrderByCollectedAtAsc(Long productId);

    // US27 — courbe de prix sur une période
    List<PriceSnapshot> findByProductIdAndCollectedAtGreaterThanEqualOrderByCollectedAtAsc(Long productId, Instant from);
    Optional<PriceSnapshot> findTopByProductIdAndCollectedAtLessThanOrderByCollectedAtDesc(Long productId, Instant before);
    Optional<PriceSnapshot> findTopByProductIdOrderByCollectedAtDesc(Long productId);
}
