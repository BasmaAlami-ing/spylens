package com.spylens.repository;

import com.spylens.entity.PriceSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {
    List<PriceSnapshot> findByProductIdOrderByCollectedAtDesc(Long productId);
    Optional<PriceSnapshot> findTopByProductIdOrderByCollectedAtDesc(Long productId);
}
