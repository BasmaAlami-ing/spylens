package com.spylens.entity;

import com.spylens.auth.User;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * US29 — une alerte déclenchée (historique).
 *
 * <p>Les informations de l'alerte (identifiant, type, canal) sont recopiées : l'historique reste
 * lisible même si l'alerte est supprimée ensuite. La contrainte (alert_id, event_id) garantit
 * une seule notification par alerte et par changement (US17).
 */
@Entity
@Table(name = "alert_notifications",
       uniqueConstraints = @UniqueConstraint(columnNames = {"alert_id", "event_id"}),
       indexes = @Index(columnList = "user_id, triggered_at"))
public class AlertNotification {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Pas de clé étrangère : l'alerte peut être supprimée sans effacer l'historique. */
    @Column(name = "alert_id")
    private Long alertId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private ProductEvent event;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private ProductEvent.EventType type;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private Alert.Channel channel;

    /** false si le canal n'est pas disponible (Telegram, US18 non réalisée). */
    @Column(nullable = false)
    private boolean delivered;

    @Column(name = "old_value", precision = 12, scale = 2)
    private BigDecimal oldValue;

    @Column(name = "new_value", precision = 12, scale = 2)
    private BigDecimal newValue;

    @Column(length = 3)
    private String currency;

    @Column(name = "triggered_at", nullable = false)
    private Instant triggeredAt = Instant.now();

    public AlertNotification() {}

    public AlertNotification(Alert alert, ProductEvent event, boolean delivered,
                             BigDecimal oldValue, BigDecimal newValue, String currency) {
        this.user = alert.getUser();
        this.alertId = alert.getId();
        this.product = event.getProduct();
        this.event = event.getId() != null ? event : null;
        this.type = event.getType();
        this.channel = alert.getChannel();
        this.delivered = delivered;
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.currency = currency;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public Long getAlertId() { return alertId; }
    public Product getProduct() { return product; }
    public ProductEvent getEvent() { return event; }
    public ProductEvent.EventType getType() { return type; }
    public Alert.Channel getChannel() { return channel; }
    public boolean isDelivered() { return delivered; }
    public BigDecimal getOldValue() { return oldValue; }
    public BigDecimal getNewValue() { return newValue; }
    public String getCurrency() { return currency; }

    public Instant getTriggeredAt() { return triggeredAt; }
    public void setTriggeredAt(Instant triggeredAt) { this.triggeredAt = triggeredAt; }
}
