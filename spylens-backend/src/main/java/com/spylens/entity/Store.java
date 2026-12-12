package com.spylens.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "stores")
public class Store {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String domain;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Platform platform = Platform.GENERIC;

    @Column(name = "last_scanned_at")
    private Instant lastScannedAt;

    public enum Platform { SHOPIFY, GENERIC }

    public Store() {}

    public Store(String domain, Platform platform) {
        this.domain = domain;
        this.platform = platform;
    }

    public Long getId() { return id; }

    public String getDomain() { return domain; }
    public void setDomain(String domain) { this.domain = domain; }

    public Platform getPlatform() { return platform; }
    public void setPlatform(Platform platform) { this.platform = platform; }

    public Instant getLastScannedAt() { return lastScannedAt; }
    public void setLastScannedAt(Instant lastScannedAt) { this.lastScannedAt = lastScannedAt; }
}
