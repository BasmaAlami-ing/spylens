package com.spylens.repository;

import com.spylens.entity.Alert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    List<Alert> findByUserId(Long userId);
    List<Alert> findByProductIdAndActiveTrue(Long productId);
    boolean existsByUserIdAndProductIdAndType(Long userId, Long productId, Alert.AlertType type);
    long countByUserIdAndActiveTrue(Long userId);   // US26
}
