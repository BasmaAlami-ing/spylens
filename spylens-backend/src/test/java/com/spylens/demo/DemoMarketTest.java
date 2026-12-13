package com.spylens.demo;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.Alert;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.notification.EmailNotifier;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Marché vivant : les boutiques fictives changent leurs prix d'elles-mêmes. */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {"spylens.demo.enabled=true", "spylens.demo.market-minutes=10"})
class DemoMarketTest {

    @Autowired DemoMarket market;
    @Autowired UserRepository userRepo;
    @Autowired StoreRepository storeRepo;
    @Autowired ProductRepository productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired AlertRepository alertRepo;
    @MockBean EmailNotifier emailNotifier;

    @Test
    void demo_store_prices_move_by_themselves_and_real_stores_never_do() {
        assertThat(market.isActive()).isTrue();
        assertThat(market.minutes()).isEqualTo(10);

        Store demoStore = storeRepo.save(new Store("marche-" + System.nanoTime() + ".example", Store.Platform.GENERIC));
        Product demo = productRepo.save(new Product(demoStore, "Casque démo", "https://" + demoStore.getDomain() + "/casque"));
        snapshotRepo.save(new PriceSnapshot(demo, new BigDecimal("319.99"), "EUR", true));
        User user = userRepo.save(new User("marche-" + System.nanoTime() + "@example.com", "hash-mot-de-passe"));
        alertRepo.save(new Alert(user, demo, Alert.AlertType.PRICE_DROP, null, Alert.Channel.EMAIL));

        Store realStore = storeRepo.save(new Store("vraie-" + System.nanoTime() + ".com", Store.Platform.GENERIC));
        Product real = productRepo.save(new Product(realStore, "Vrai produit", "https://" + realStore.getDomain() + "/p"));
        snapshotRepo.save(new PriceSnapshot(real, new BigDecimal("59.90"), "EUR", true));

        for (int i = 0; i < 6; i++) {
            assertThat(market.changeOnePrice()).isPresent();
        }
        // Chaque changement a créé un relevé chez une boutique fictive, jamais chez la vraie
        assertThat(snapshotRepo.findByProductIdOrderByCollectedAtDesc(real.getId())).hasSize(1);
        long demoReadings = productRepo.findByStore_DomainEndingWith(".example").stream()
                .mapToLong(p -> snapshotRepo.findByProductIdOrderByCollectedAtDesc(p.getId()).size()).sum();
        assertThat(demoReadings).isGreaterThanOrEqualTo(7);
    }

    @Test
    void prices_look_like_real_prices() {
        assertThat(DemoMarket.pretty(287.43, 319.99)).isEqualTo(287.99);
        assertThat(DemoMarket.pretty(14.2, 16.90)).isEqualTo(14.90);
        assertThat(DemoMarket.pretty(319.5, 319.99)).isEqualTo(318.99);   // jamais le même prix
    }
}
