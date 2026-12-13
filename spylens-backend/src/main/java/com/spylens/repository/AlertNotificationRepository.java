package com.spylens.repository;

import com.spylens.entity.AlertNotification;
import com.spylens.entity.ProductEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AlertNotificationRepository extends JpaRepository<AlertNotification, Long> {

    boolean existsByAlertIdAndEventId(Long alertId, Long eventId);

    /** Alertes déclenchées par ces événements (mode démonstration : nombre d'emails partis). */
    long countByEventIdIn(java.util.Collection<Long> eventIds);

    /** Historique de l'utilisateur, plus récentes en premier ; filtres facultatifs (null = tous). */
    @Query(value = "select n from AlertNotification n where n.user.id = :userId " +
                   "and (:productId is null or n.product.id = :productId) " +
                   "and (:type is null or n.type = :type) " +
                   "order by n.triggeredAt desc, n.id desc",
           countQuery = "select count(n) from AlertNotification n where n.user.id = :userId " +
                        "and (:productId is null or n.product.id = :productId) " +
                        "and (:type is null or n.type = :type)")
    Page<AlertNotification> history(@Param("userId") Long userId,
                                    @Param("productId") Long productId,
                                    @Param("type") ProductEvent.EventType type,
                                    Pageable page);

    /** [id, titre, domaine] des produits présents dans l'historique (pour le filtre). */
    @Query("select distinct n.product.id, n.product.title, n.product.store.domain " +
           "from AlertNotification n where n.user.id = :userId")
    List<Object[]> productsInHistory(@Param("userId") Long userId);

    @Query("select distinct n.type from AlertNotification n where n.user.id = :userId")
    List<ProductEvent.EventType> typesInHistory(@Param("userId") Long userId);
}
