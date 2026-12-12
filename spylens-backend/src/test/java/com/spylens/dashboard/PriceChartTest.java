package com.spylens.dashboard;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.entity.Watchlist;
import com.spylens.auth.UserRepository;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import com.spylens.repository.WatchlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US27 — Courbe de prix. Relevés du produit (jours avant aujourd'hui) :
 *   J-60 : 150 €   J-20 : 129,90 €   J-10 : 99,90 € (rupture)   J-5 : 109,90 €   J-2 : 89,90 €
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PriceChartTest {

    @Autowired MockMvc                 mockMvc;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired WatchlistRepository     watchlistRepo;
    @Autowired UserRepository          userRepo;

    private Product product;
    private String  token;
    private String  domain;

    @BeforeEach
    void setUp() throws Exception {
        long n = System.nanoTime();
        domain = "chart-" + n + ".com";
        Store store = storeRepo.save(new Store(domain, Store.Platform.GENERIC));
        product = productRepo.save(new Product(store, "Chaise Scandinave Oak", "https://" + domain + "/p/chaise"));
        snap(150.00, 60, true);
        snap(129.90, 20, true);
        snap(99.90, 10, false);
        snap(109.90, 5, true);
        snap(89.90, 2, true);

        String email = "chart_" + n + "@example.com";
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        token = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
        watchlistRepo.save(new Watchlist(userRepo.findByEmail(email).orElseThrow(), product));
    }

    private void snap(double price, int daysAgo, boolean inStock) {
        PriceSnapshot s = new PriceSnapshot(product, BigDecimal.valueOf(price), "EUR", inStock);
        s.setCollectedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        snapshotRepo.save(s);
    }

    private ResultActions chart(Long id, String query) throws Exception {
        return mockMvc.perform(get("/dashboard/products/" + id + "/price-chart" + query)
                .header("Authorization", "Bearer " + token));
    }

    // ── Choix de la période ──────────────────────────────────────────────
    @Test
    void seven_days_starts_from_the_price_known_before_the_period() throws Exception {
        chart(product.getId(), "?days=7")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(7))
                .andExpect(jsonPath("$.startPrice").value(99.90))                 // relevé de J-10
                .andExpect(jsonPath("$.points[*].kind", contains("START", "SNAPSHOT", "SNAPSHOT", "NOW")))
                .andExpect(jsonPath("$.points[*].price", contains(99.90, 109.90, 89.90, 89.90)))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.storeDomain").value(domain));
    }

    @Test
    void thirty_and_ninety_days_include_more_history() throws Exception {
        chart(product.getId(), "?days=30")
                .andExpect(jsonPath("$.startPrice").value(150.0))
                .andExpect(jsonPath("$.points.length()").value(6));               // START + 4 relevés + NOW

        chart(product.getId(), "?days=90")
                .andExpect(jsonPath("$.startPrice").doesNotExist())               // rien avant J-90
                .andExpect(jsonPath("$.points[0].kind").value("SNAPSHOT"))
                .andExpect(jsonPath("$.points[0].price").value(150.0))
                .andExpect(jsonPath("$.points.length()").value(6));               // 5 relevés + NOW
    }

    // ── Baisses détectées ────────────────────────────────────────────────
    @Test
    void drops_are_detected_with_percentage_and_latest_flag() throws Exception {
        chart(product.getId(), "?days=30")
                .andExpect(jsonPath("$.drops.length()").value(3))
                .andExpect(jsonPath("$.drops[0].oldPrice").value(150.0))
                .andExpect(jsonPath("$.drops[0].newPrice").value(129.90))
                .andExpect(jsonPath("$.drops[0].pct").value(-13.4))
                .andExpect(jsonPath("$.drops[1].pct").value(-23.1))               // 129,90 → 99,90
                .andExpect(jsonPath("$.drops[2].newPrice").value(89.90))          // 109,90 → 89,90 (la hausse n'est pas une baisse)
                .andExpect(jsonPath("$.drops[2].pct").value(-18.2))
                .andExpect(jsonPath("$.drops[*].latest", contains(false, false, true)));
    }

    @Test
    void stats_summarise_the_period() throws Exception {
        chart(product.getId(), "?days=30")
                .andExpect(jsonPath("$.stats.current").value(89.90))
                .andExpect(jsonPath("$.stats.min").value(89.90))
                .andExpect(jsonPath("$.stats.max").value(150.0))
                .andExpect(jsonPath("$.stats.changePct").value(-40.1))            // 150 → 89,90
                .andExpect(jsonPath("$.stats.dropCount").value(3));
    }

    @Test
    void each_product_has_its_own_curve() throws Exception {
        Product other = productRepo.save(new Product(product.getStore(), "Table", "https://" + domain + "/p/table"));
        PriceSnapshot s = new PriceSnapshot(other, BigDecimal.valueOf(300), "EUR", true);
        s.setCollectedAt(Instant.now().minus(3, ChronoUnit.DAYS));
        snapshotRepo.save(s);

        chart(other.getId(), "?days=30")
                .andExpect(jsonPath("$.title").value("Table"))
                .andExpect(jsonPath("$.points[*].price", contains(300.0, 300.0)))
                .andExpect(jsonPath("$.drops").isEmpty());
    }

    @Test
    void product_without_snapshot_has_empty_curve() throws Exception {
        Product empty = productRepo.save(new Product(product.getStore(), "Nouveau", "https://" + domain + "/p/new"));
        chart(empty.getId(), "?days=30")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points").isEmpty())
                .andExpect(jsonPath("$.stats").doesNotExist());
    }

    // ── Erreurs et documentation ─────────────────────────────────────────
    @Test
    void errors_auth_and_docs() throws Exception {
        chart(Long.MAX_VALUE, "?days=30").andExpect(status().isNotFound());
        chart(product.getId(), "?days=0").andExpect(status().isBadRequest());
        mockMvc.perform(get("/dashboard/products/" + product.getId() + "/price-chart")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/dashboard/products/{productId}/price-chart'].get").exists());
    }

    @Test
    void watchlist_now_includes_store_domain() throws Exception {
        mockMvc.perform(get("/watchlist").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].storeDomain").value(domain))
                .andExpect(jsonPath("$[0].productId").value(product.getId()));
    }
}
