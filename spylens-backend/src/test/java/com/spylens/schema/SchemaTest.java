package com.spylens.schema;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.*;
import com.spylens.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SchemaTest {

    @Autowired UserRepository          userRepo;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired WatchlistRepository     watchlistRepo;
    @Autowired AlertRepository         alertRepo;

    @Test
    void all_tables_exist_and_accept_data() {
        // users
        assertThat(userRepo).isNotNull();

        // stores
        Store store = storeRepo.save(new Store("test-shop.com", Store.Platform.SHOPIFY));
        assertThat(store.getId()).isNotNull();
        assertThat(storeRepo.findByDomain("test-shop.com")).isPresent();

        // products
        Product product = productRepo.save(
                new Product(store, "Air Run", "https://test-shop.com/products/air-run"));
        assertThat(product.getId()).isNotNull();
        assertThat(productRepo.findByUrl("https://test-shop.com/products/air-run")).isPresent();

        // price_snapshots — chaque prix est daté
        PriceSnapshot snap = snapshotRepo.save(
                new PriceSnapshot(product, new BigDecimal("75.50"), "EUR", true));
        assertThat(snap.getId()).isNotNull();
        assertThat(snap.getCollectedAt()).isNotNull();
        assertThat(snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId()))
                .isPresent()
                .get()
                .extracting(PriceSnapshot::getPrice)
                .isEqualTo(new BigDecimal("75.50"));

        // watchlists
        User user = userRepo.save(new User("watcher@example.com", "hashed_password"));
        Watchlist wl = watchlistRepo.save(new Watchlist(user, product));
        assertThat(wl.getId()).isNotNull();
        assertThat(watchlistRepo.findByUserId(user.getId())).hasSize(1);

        // alerts
        Alert alert = alertRepo.save(new Alert(
                user, product,
                Alert.AlertType.PRICE_DROP,
                new BigDecimal("10.00"),
                Alert.Channel.EMAIL));
        assertThat(alert.getId()).isNotNull();
        assertThat(alert.isActive()).isTrue();
        assertThat(alertRepo.findByProductIdAndActiveTrue(product.getId())).hasSize(1);
    }

    @Test
    void price_snapshot_is_dated() {
        Store store = storeRepo.save(new Store("dated-shop.com", Store.Platform.GENERIC));
        Product product = productRepo.save(
                new Product(store, "Chaise", "https://dated-shop.com/p/chaise"));
        PriceSnapshot snap = snapshotRepo.save(
                new PriceSnapshot(product, new BigDecimal("129.90"), "MAD", false));
        assertThat(snap.getCollectedAt()).isNotNull();
    }

    @Test
    void watchlist_accepts_store_follow() {
        Store store = storeRepo.save(new Store("store-follow.com", Store.Platform.SHOPIFY));
        User user = userRepo.save(new User("follower@example.com", "hashed_password"));
        Watchlist wl = watchlistRepo.save(new Watchlist(user, store));
        assertThat(wl.getId()).isNotNull();
        assertThat(watchlistRepo.existsByUserIdAndStoreId(user.getId(), store.getId())).isTrue();
    }
}
