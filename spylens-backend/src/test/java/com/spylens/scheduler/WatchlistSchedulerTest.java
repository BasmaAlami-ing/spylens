package com.spylens.scheduler;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.entity.Watchlist;
import com.spylens.extraction.ExtractionClient;
import com.spylens.extraction.ExtractionException;
import com.spylens.extraction.ExtractionResponse;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import com.spylens.repository.WatchlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class WatchlistSchedulerTest {

    @Autowired WatchlistScheduler      scheduler;
    @Autowired WatchlistRepository     watchlistRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired StoreRepository         storeRepo;
    @Autowired UserRepository          userRepo;

    @MockBean ExtractionClient extractionClient;

    private Product product;

    @BeforeEach
    void setUp() {
        Store store = storeRepo.save(new Store("test-sched.com", Store.Platform.SHOPIFY));
        product = productRepo.save(new Product(store, "Air Run", "https://test-sched.com/products/air-run"));
        User user = userRepo.save(new User("sched@example.com", "hashed_password_ok"));
        watchlistRepo.save(new Watchlist(user, product));
    }

    @Test
    void scheduler_saves_snapshot_when_price_changes() {
        ExtractionResponse resp = new ExtractionResponse(
                product.getUrl(), "Air Run", 75.5, "EUR",
                true, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z");
        when(extractionClient.extractProduct(anyString())).thenReturn(resp);

        scheduler.scanWatchedProducts();

        List<PriceSnapshot> snaps = snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId());
        assertThat(snaps).hasSize(1);
        assertThat(snaps.get(0).getPrice().doubleValue()).isEqualTo(75.5);
        assertThat(snaps.get(0).getCurrency()).isEqualTo("EUR");
        assertThat(snaps.get(0).getInStock()).isTrue();
    }

    @Test
    void scheduler_does_not_duplicate_snapshot_when_price_unchanged() {
        ExtractionResponse resp = new ExtractionResponse(
                product.getUrl(), "Air Run", 75.5, "EUR",
                true, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z");
        when(extractionClient.extractProduct(anyString())).thenReturn(resp);

        scheduler.scanWatchedProducts();
        scheduler.scanWatchedProducts(); // 2ème passage — même prix

        List<PriceSnapshot> snaps = snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId());
        assertThat(snaps).hasSize(1); // pas de doublon
    }

    @Test
    void scheduler_adds_snapshot_when_price_drops() {
        ExtractionResponse first = new ExtractionResponse(
                product.getUrl(), "Air Run", 80.0, "EUR",
                true, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z");
        ExtractionResponse second = new ExtractionResponse(
                product.getUrl(), "Air Run", 65.0, "EUR",
                true, null, null, null, List.of(), "shopify", "2026-01-02T00:00:00Z");

        when(extractionClient.extractProduct(anyString()))
                .thenReturn(first)
                .thenReturn(second);

        scheduler.scanWatchedProducts(); // prix = 80
        scheduler.scanWatchedProducts(); // prix = 65

        List<PriceSnapshot> snaps = snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId());
        assertThat(snaps).hasSize(2);
    }

    @Test
    void scheduler_continues_when_one_product_fails() {
        // Premier produit échoue
        Store store2 = storeRepo.save(new Store("other-sched.com", Store.Platform.GENERIC));
        Product product2 = productRepo.save(new Product(store2, "Boot", "https://other-sched.com/products/boot"));
        User user2 = userRepo.save(new User("sched2@example.com", "hashed_password_ok"));
        watchlistRepo.save(new Watchlist(user2, product2));

        when(extractionClient.extractProduct(product.getUrl()))
                .thenThrow(new ExtractionException("Erreur", 502));
        when(extractionClient.extractProduct(product2.getUrl()))
                .thenReturn(new ExtractionResponse(
                        product2.getUrl(), "Boot", 50.0, "EUR",
                        true, null, null, null, List.of(), "jsonld", "2026-01-01T00:00:00Z"));

        scheduler.scanWatchedProducts();

        // product2 doit avoir un snapshot malgré l'échec de product
        assertThat(snapshotRepo.findByProductIdOrderByCollectedAtDesc(product2.getId())).hasSize(1);
        assertThat(snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId())).isEmpty();
    }

    // ── Stock inconnu (Shopify) : avant, NullPointerException et aucun relevé ──
    @Test
    void unknown_stock_is_recorded_and_not_counted_as_a_change() {
        ExtractionResponse noStock = new ExtractionResponse(
                product.getUrl(), "Air Run", 59.9, "EUR",
                null, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z");
        when(extractionClient.extractProduct(anyString())).thenReturn(noStock);

        assertThat(scheduler.scanProduct(product)).isTrue();   // premier relevé, stock inconnu
        assertThat(scheduler.scanProduct(product)).isTrue();   // même prix, stock toujours inconnu

        List<PriceSnapshot> snaps = snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId());
        assertThat(snaps).hasSize(1);
        assertThat(snaps.get(0).getPrice().doubleValue()).isEqualTo(59.9);
        assertThat(snaps.get(0).getInStock()).isNull();
    }

    @Test
    void scan_reports_unreadable_pages() {
        when(extractionClient.extractProduct(anyString())).thenThrow(new ExtractionException("Bloqué", 403));
        assertThat(scheduler.scanProduct(product)).isFalse();

        reset(extractionClient);   // le service Python ne répond rien
        assertThat(scheduler.scanProduct(product)).isFalse();
        assertThat(snapshotRepo.findByProductIdOrderByCollectedAtDesc(product.getId())).isEmpty();
    }
}
