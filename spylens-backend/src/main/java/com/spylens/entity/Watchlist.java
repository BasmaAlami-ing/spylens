package com.spylens.entity;

import com.spylens.auth.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "watchlists",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "product_id", "store_id"}))
public class Watchlist {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Suivi d'un produit précis (null si on suit toute une boutique). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    /** Suivi de toute une boutique (null si on suit un produit précis). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @Column(name = "added_at", nullable = false)
    private Instant addedAt = Instant.now();

    public Watchlist() {}

    public Watchlist(User user, Product product) {
        this.user = user;
        this.product = product;
    }

    public Watchlist(User user, Store store) {
        this.user = user;
        this.store = store;
    }

    public Long getId() { return id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }

    public Store getStore() { return store; }
    public void setStore(Store store) { this.store = store; }

    public Instant getAddedAt() { return addedAt; }
    public void setAddedAt(Instant addedAt) { this.addedAt = addedAt; }
}
