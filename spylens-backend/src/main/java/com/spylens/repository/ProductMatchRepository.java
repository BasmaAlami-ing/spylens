package com.spylens.repository;

import com.spylens.entity.ProductMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductMatchRepository extends JpaRepository<ProductMatch, Long> {

    /** Corrections de l'utilisateur qui concernent ce produit (d'un côté ou de l'autre). */
    @Query("select m from ProductMatch m where m.user.id = :userId " +
           "and (m.productA.id = :productId or m.productB.id = :productId)")
    List<ProductMatch> findForProduct(@Param("userId") Long userId, @Param("productId") Long productId);

    Optional<ProductMatch> findByUserIdAndProductAIdAndProductBId(Long userId, Long productAId, Long productBId);
}
