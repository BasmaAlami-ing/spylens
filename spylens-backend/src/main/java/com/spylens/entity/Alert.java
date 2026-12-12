package com.spylens.entity;

import com.spylens.auth.User;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "alerts")
public class Alert {

    public enum AlertType { PRICE_DROP, PRICE_RISE, OUT_OF_STOCK, BACK_IN_STOCK, NEW_PRODUCT, PRICE_ANOMALY }
    public enum Channel   { EMAIL, TELEGRAM }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)   // VARCHAR et pas ENUM MySQL : on peut ajouter des types
    @Column(nullable = false, length = 30)
    private AlertType type;

    /** Seuil en pourcentage ou en valeur absolue selon le type. */
    @Column(precision = 10, scale = 2)
    private BigDecimal threshold;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private Channel channel;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Alert() {}

    public Alert(User user, Product product, AlertType type, BigDecimal threshold, Channel channel) {
        this.user = user;
        this.product = product;
        this.type = type;
        this.threshold = threshold;
        this.channel = channel;
    }

    public Long getId() { return id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }

    public AlertType getType() { return type; }
    public void setType(AlertType type) { this.type = type; }

    public BigDecimal getThreshold() { return threshold; }
    public void setThreshold(BigDecimal threshold) { this.threshold = threshold; }

    public Channel getChannel() { return channel; }
    public void setChannel(Channel channel) { this.channel = channel; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
