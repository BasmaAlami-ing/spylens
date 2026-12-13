package com.spylens.repository;

import com.spylens.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByStoreId(Long storeId);
    List<Product> findByStoreIdIn(Collection<Long> storeIds);
    /** Mode démonstration : produits des boutiques fictives (domaine en .example). */
    List<Product> findByStore_DomainEndingWith(String suffix);
    Optional<Product> findByUrl(String url);
    boolean existsByUrl(String url);
}
