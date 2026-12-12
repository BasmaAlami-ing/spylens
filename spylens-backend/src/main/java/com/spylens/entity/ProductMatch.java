package com.spylens.entity;

import com.spylens.auth.User;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

/**
 * US22 — correction manuelle d'un appariement par un utilisateur.
 * La paire est rangée avec {@code productA.id < productB.id} pour être unique.
 */
@Entity
@Table(name = "product_matches",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "product_a_id", "product_b_id"}))
public class ProductMatch {

    public enum Status { CONFIRMED, REJECTED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_a_id", nullable = false)
    private Product productA;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_b_id", nullable = false)
    private Product productB;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public ProductMatch() {}

    public ProductMatch(User user, Product a, Product b, Status status) {
        this.user = user;
        boolean ordered = a.getId() < b.getId();
        this.productA = ordered ? a : b;
        this.productB = ordered ? b : a;
        this.status = status;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public Product getProductA() { return productA; }
    public Product getProductB() { return productB; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    /** L'autre produit de la paire. */
    public Product other(Long productId) {
        return productA.getId().equals(productId) ? productB : productA;
    }
}
