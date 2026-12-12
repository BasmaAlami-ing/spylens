package com.spylens.repository;

import com.spylens.entity.Store;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StoreRepository extends JpaRepository<Store, Long> {
    Optional<Store> findByDomain(String domain);
    boolean existsByDomain(String domain);
}
