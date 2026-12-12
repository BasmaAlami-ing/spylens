package com.spylens.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Journal des changements détectés sur un produit.
 * Correspond à la table "events" du cahier des charges.
 */
@Entity
@Table(name = "events")
public class ProductEvent {

    public enum EventType {
        PRICE_DROP,       // baisse de prix
        PRICE_RISE,       // hausse de prix
        OUT_OF_STOCK,     // rupture de stock
        BACK_IN_STOCK,    // retour en stock
        NEW_PRODUCT,      // nouveau produit détecté
        PRODUCT_REMOVED,  // produit retiré
        PRICE_ANOMALY     // US23 : prix anormal (old_value = médiane, new_value = prix)
    }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)   // VARCHAR et pas ENUM MySQL : on peut ajouter des types
    @Column(nullable = false, length = 30)
    private EventType type;

    @Column(name = "old_value", precision = 12, scale = 2)
    private BigDecimal oldValue;

    @Column(name = "new_value", precision = 12, scale = 2)
    private BigDecimal newValue;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt = Instant.now();

    public ProductEvent() {}

    public ProductEvent(Product product, EventType type,
                        BigDecimal oldValue, BigDecimal newValue) {
        this.product    = product;
        this.type       = type;
        this.oldValue   = oldValue;
        this.newValue   = newValue;
        this.occurredAt = Instant.now();
    }

    public Long getId() { return id; }

    public Product getProduct() { return product; }

    public EventType getType() { return type; }

    public BigDecimal getOldValue() { return oldValue; }
    public BigDecimal getNewValue() { return newValue; }

    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant t) { this.occurredAt = t; }
}
