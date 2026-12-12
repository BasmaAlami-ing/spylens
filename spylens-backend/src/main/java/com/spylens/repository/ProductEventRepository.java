package com.spylens.repository;

import com.spylens.entity.ProductEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductEventRepository extends JpaRepository<ProductEvent, Long> {
    List<ProductEvent> findByProductIdOrderByOccurredAtDesc(Long productId);
    List<ProductEvent> findTop50ByOrderByOccurredAtDesc();
}
