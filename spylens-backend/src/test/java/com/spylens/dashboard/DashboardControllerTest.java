package com.spylens.dashboard;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.*;
import com.spylens.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US26 — Vue d'ensemble. Données de l'utilisatrice A :
 *   3 produits suivis (P1, P2, P3), 2 boutiques, 2 alertes actives + 1 désactivée,
 *   événements récents : P1 PRICE_DROP + PRICE_ANOMALY, P2 OUT_OF_STOCK ;
 *   P1 PRICE_RISE il y a 10 jours ; P4 (non suivi) PRICE_DROP récent.
 * L'utilisateur B a ses propres données, jamais comptées pour A.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardControllerTest {

    @Autowired MockMvc                mockMvc;
    @Autowired UserRepository         userRepo;
    @Autowired StoreRepository        storeRepo;
    @Autowired ProductRepository      productRepo;
    @Autowired WatchlistRepository    watchlistRepo;
    @Autowired AlertRepository        alertRepo;
    @Autowired ProductEventRepository eventRepo;

    private long   n;
    private String tokenA, tokenB;
    private User   userA, userB;
    private Store  s1, s2;
    private Product p1, p2, p3, p4;

    @BeforeEach
    void setUp() throws Exception {
        n = System.nanoTime();
        tokenA = login("dash_a_" + n + "@example.com");
        tokenB = login("dash_b_" + n + "@example.com");
        userA = userRepo.findByEmail("dash_a_" + n + "@example.com").orElseThrow();
        userB = userRepo.findByEmail("dash_b_" + n + "@example.com").orElseThrow();

        s1 = storeRepo.save(new Store("d1-" + n + ".com", Store.Platform.SHOPIFY));
        s2 = storeRepo.save(new Store("d2-" + n + ".com", Store.Platform.GENERIC));
        p1 = product(s1, "Chaise"); p2 = product(s1, "Table"); p3 = product(s2, "Lampe"); p4 = product(s2, "Tapis");

        for (Product p : List.of(p1, p2, p3)) watchlistRepo.save(new Watchlist(userA, p));
        for (Store s : List.of(s1, s2)) watchlistRepo.save(new Watchlist(userA, s));
        alert(userA, p1, true); alert(userA, p2, true); alert(userA, p3, false);

        event(p1, ProductEvent.EventType.PRICE_DROP, 1);
        event(p1, ProductEvent.EventType.PRICE_ANOMALY, 1);
        event(p2, ProductEvent.EventType.OUT_OF_STOCK, 2);
        event(p1, ProductEvent.EventType.PRICE_RISE, 10);          // hors période de 7 jours
        event(p4, ProductEvent.EventType.PRICE_DROP, 1);           // produit non suivi par A

        // Données de B (ne doivent jamais apparaître chez A)
        watchlistRepo.save(new Watchlist(userB, p4));
        watchlistRepo.save(new Watchlist(userB, s2));
        alert(userB, p4, true);
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private String login(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private Product product(Store s, String title) {
        return productRepo.save(new Product(s, title, "https://" + s.getDomain() + "/p/" + title));
    }

    private void alert(User u, Product p, boolean active) {
        Alert a = new Alert(u, p, Alert.AlertType.PRICE_DROP, BigDecimal.TEN, Alert.Channel.EMAIL);
        a.setActive(active);
        alertRepo.save(a);
    }

    private void event(Product p, ProductEvent.EventType type, int daysAgo) {
        eventAt(p, type, Instant.now().minus(daysAgo, ChronoUnit.DAYS));
    }

    private void eventAt(Product p, ProductEvent.EventType type, Instant occurredAt) {
        ProductEvent e = new ProductEvent(p, type, BigDecimal.valueOf(100), BigDecimal.valueOf(90));
        e.setOccurredAt(occurredAt);
        eventRepo.save(e);
    }

    private ResultActions summary(String token, String query) throws Exception {
        return mockMvc.perform(get("/dashboard/summary" + query).header("Authorization", "Bearer " + token));
    }

    // ── Les 4 indicateurs ────────────────────────────────────────────────
    @Test
    void four_indicators_match_the_database() throws Exception {
        summary(tokenA, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodDays").value(7))
                .andExpect(jsonPath("$.followedProducts").value(3))
                .andExpect(jsonPath("$.changes").value(2))                     // DROP + OUT_OF_STOCK (l'anomalie qualifie la baisse)
                .andExpect(jsonPath("$.changesByType.PRICE_DROP").value(1))
                .andExpect(jsonPath("$.changesByType.OUT_OF_STOCK").value(1))
                .andExpect(jsonPath("$.changesByType.PRICE_ANOMALY").value(1))
                .andExpect(jsonPath("$.changesByType.PRICE_RISE").doesNotExist())
                .andExpect(jsonPath("$.activeAlerts").value(2))
                .andExpect(jsonPath("$.stores").value(2));

        // Recoupement direct avec la base
        assertThat(watchlistRepo.findByUserId(userA.getId()).stream().filter(w -> w.getProduct() != null)).hasSize(3);
        assertThat(alertRepo.findByUserId(userA.getId()).stream().filter(Alert::isActive)).hasSize(2);
    }

    @Test
    void activity_per_day_and_comparison_with_the_previous_period() throws Exception {
        // Limite de la période : 7 jours entiers. Juste avant le premier jour → période précédente,
        // dans les indicateurs comme dans la courbe ; au début du premier jour → période en cours.
        java.time.ZoneId paris = java.time.ZoneId.of("Europe/Paris");
        Instant firstDay = java.time.LocalDate.now(paris).minusDays(6).atStartOfDay(paris).toInstant();
        eventAt(p2, ProductEvent.EventType.PRICE_DROP, firstDay.minusSeconds(60));
        eventAt(p3, ProductEvent.EventType.PRICE_DROP, firstDay);

        summary(tokenA, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activity.length()").value(7))                 // un point par jour
                .andExpect(jsonPath("$.activity[6].date").value(java.time.LocalDate.now(java.time.ZoneId.of("Europe/Paris")).toString()))
                .andExpect(jsonPath("$.changes").value(3))
                .andExpect(jsonPath("$.activity[0].changes").value(1))               // début du premier jour
                .andExpect(jsonPath("$.previousChanges").value(2))                   // hausse d'il y a 10 jours + veille du premier jour
                .andExpect(jsonPath("$.followedAdded").value(3));
        String body = summary(tokenA, "").andReturn().getResponse().getContentAsString();
        long total = 0;
        for (var d : new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("activity")) total += d.get("changes").asLong();
        org.assertj.core.api.Assertions.assertThat(total).isEqualTo(3);                // hors prix anormal, comme « changes »
    }

    @Test
    void longer_period_includes_older_changes() throws Exception {
        summary(tokenA, "?days=30")
                .andExpect(jsonPath("$.periodDays").value(30))
                .andExpect(jsonPath("$.changes").value(3))
                .andExpect(jsonPath("$.changesByType.PRICE_RISE").value(1));
    }

    @Test
    void recent_changes_are_listed_most_recent_first() throws Exception {
        summary(tokenA, "")
                .andExpect(jsonPath("$.recentChanges.length()").value(3))
                .andExpect(jsonPath("$.recentChanges[2].type").value("OUT_OF_STOCK"))
                .andExpect(jsonPath("$.recentChanges[2].productTitle").value("Table"))
                .andExpect(jsonPath("$.recentChanges[2].storeDomain").value(s1.getDomain()));
    }

    @Test
    void each_user_only_sees_their_own_numbers() throws Exception {
        summary(tokenB, "")
                .andExpect(jsonPath("$.followedProducts").value(1))
                .andExpect(jsonPath("$.changes").value(1))                     // P4 PRICE_DROP
                .andExpect(jsonPath("$.activeAlerts").value(1))
                .andExpect(jsonPath("$.stores").value(1));
    }

    @Test
    void new_user_has_zeros() throws Exception {
        summary(login("dash_c_" + n + "@example.com"), "")
                .andExpect(jsonPath("$.followedProducts").value(0))
                .andExpect(jsonPath("$.changes").value(0))
                .andExpect(jsonPath("$.activeAlerts").value(0))
                .andExpect(jsonPath("$.stores").value(0))
                .andExpect(jsonPath("$.recentChanges").isEmpty());
    }

    // ── Performance : moins de 3 secondes ────────────────────────────────
    @Test
    void summary_answers_well_under_3_seconds_with_many_rows() throws Exception {
        Store big = storeRepo.save(new Store("big-" + n + ".com", Store.Platform.GENERIC));
        List<Product> products = new ArrayList<>();
        for (int i = 0; i < 200; i++) products.add(productRepo.save(new Product(big, "Produit " + i, "https://big-" + n + ".com/" + i)));
        List<Watchlist> wl = products.stream().map(p -> new Watchlist(userA, p)).toList();
        watchlistRepo.saveAll(wl);
        List<ProductEvent> events = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            ProductEvent e = new ProductEvent(products.get(i % 200), ProductEvent.EventType.PRICE_DROP, BigDecimal.TEN, BigDecimal.ONE);
            e.setOccurredAt(Instant.now().minus(i % 60, ChronoUnit.DAYS));
            events.add(e);
        }
        eventRepo.saveAll(events);

        long start = System.nanoTime();
        summary(tokenA, "?days=90").andExpect(status().isOk()).andExpect(jsonPath("$.followedProducts").value(203));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertThat(ms).as("temps de réponse (ms)").isLessThan(3000);
    }

    // ── Sécurité, validation, CORS ───────────────────────────────────────
    @Test
    void requires_auth_validates_period_and_is_documented() throws Exception {
        mockMvc.perform(get("/dashboard/summary")).andExpect(status().isUnauthorized());
        summary(tokenA, "?days=0").andExpect(status().isBadRequest());
        summary(tokenA, "?days=400").andExpect(status().isBadRequest());
        mockMvc.perform(get("/v3/api-docs")).andExpect(jsonPath("$.paths['/dashboard/summary'].get").exists());
    }

    @Test
    void dashboard_origin_is_allowed_by_cors() throws Exception {
        mockMvc.perform(options("/dashboard/summary")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        mockMvc.perform(options("/dashboard/summary")
                        .header(HttpHeaders.ORIGIN, "https://site-pirate.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }
}
