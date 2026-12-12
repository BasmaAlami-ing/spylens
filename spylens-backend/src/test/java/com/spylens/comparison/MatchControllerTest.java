package com.spylens.comparison;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.entity.Watchlist;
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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US22 — Apparier les produits similaires.
 *
 * Produit de référence « Chaise scandinave oak » (boutique A). Dans mes boutiques :
 *   B « Chaise Scandinave – OAK »  → AUTO (score 1)
 *   C « Chaise scandinave chêne »  → SUGGESTED (score entre 0,4 et 0,75)
 *   B « Table basse »              → sans rapport, absent
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MatchControllerTest {

    @Autowired MockMvc                 mockMvc;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired WatchlistRepository     watchlistRepo;
    @Autowired UserRepository          userRepo;

    private long    n;
    private String  token;
    private Store   storeA, storeB, storeC;
    private Product ref, auto, suggested, unrelated;

    @BeforeEach
    void setUp() throws Exception {
        n = System.nanoTime();
        token = login("match_" + n + "@example.com");
        User user = userRepo.findByEmail("match_" + n + "@example.com").orElseThrow();

        storeA = storeRepo.save(new Store("ma-" + n + ".com", Store.Platform.GENERIC));
        storeB = storeRepo.save(new Store("mb-" + n + ".com", Store.Platform.GENERIC));
        storeC = storeRepo.save(new Store("mc-" + n + ".com", Store.Platform.GENERIC));
        for (Store s : new Store[]{storeA, storeB, storeC}) watchlistRepo.save(new Watchlist(user, s));

        ref       = product(storeA, "Chaise scandinave oak", "120.00");
        auto      = product(storeB, "Chaise Scandinave – OAK", "99.00");
        suggested = product(storeC, "Chaise scandinave chêne", "89.00");
        unrelated = product(storeB, "Table basse", "40.00");
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private String login(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        return resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private Product product(Store s, String title, String price) {
        Product p = productRepo.save(new Product(s, title, "https://" + s.getDomain() + "/p/" + Math.abs(title.hashCode())));
        snapshotRepo.save(new PriceSnapshot(p, new BigDecimal(price), "EUR", true));
        return p;
    }

    private ResultActions matches(String tok) throws Exception {
        return mockMvc.perform(get("/products/" + ref.getId() + "/matches").header("Authorization", "Bearer " + tok));
    }

    private ResultActions comparison(String tok) throws Exception {
        return mockMvc.perform(get("/products/" + ref.getId() + "/comparison").header("Authorization", "Bearer " + tok));
    }

    private ResultActions correct(Product other, String status) throws Exception {
        return mockMvc.perform(put("/products/" + ref.getId() + "/matches/" + other.getId())
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\"}"));
    }

    private String idPath(Product p, String field) {
        return "$[?(@.productId == " + p.getId() + ")]." + field;
    }

    // ── Score et statut ──────────────────────────────────────────────────
    @Test
    void suggestions_show_score_and_status() throws Exception {
        matches(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].productId").value(auto.getId()))       // le plus proche d'abord
                .andExpect(jsonPath(idPath(auto, "status")).value(contains("AUTO")))
                .andExpect(jsonPath(idPath(auto, "score")).value(contains(1.0)))
                .andExpect(jsonPath(idPath(auto, "inComparison")).value(contains(true)))
                .andExpect(jsonPath(idPath(suggested, "status")).value(contains("SUGGESTED")))
                .andExpect(jsonPath(idPath(suggested, "score")).value(contains(both(greaterThanOrEqualTo(0.4)).and(lessThan(0.75)))))
                .andExpect(jsonPath(idPath(suggested, "inComparison")).value(contains(false)))
                .andExpect(jsonPath("$[*].productId", not(hasItem(unrelated.getId().intValue()))));
    }

    @Test
    void comparison_shows_score_and_auto_status() throws Exception {
        comparison(token)
                .andExpect(jsonPath("$.rows.length()").value(2))
                .andExpect(jsonPath(rowPath(auto, "matchStatus")).value(contains("AUTO")))
                .andExpect(jsonPath(rowPath(auto, "matchScore")).value(contains(1.0)))
                .andExpect(jsonPath(rowPath(ref, "matchStatus")).value(contains("REFERENCE")));
    }

    private String rowPath(Product p, String field) {
        return "$.rows[?(@.productId == " + p.getId() + ")]." + field;
    }

    // ── Corrections ──────────────────────────────────────────────────────
    @Test
    void rejecting_removes_product_from_comparison() throws Exception {
        correct(auto, "REJECTED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.inComparison").value(false));

        comparison(token)
                .andExpect(jsonPath("$.rows[*].productId", not(hasItem(auto.getId().intValue()))));
        matches(token)
                .andExpect(jsonPath(idPath(auto, "status")).value(contains("REJECTED")));
    }

    @Test
    void confirming_adds_low_score_product_to_comparison() throws Exception {
        correct(suggested, "CONFIRMED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.inComparison").value(true));

        comparison(token)
                .andExpect(jsonPath("$.rows.length()").value(3))
                .andExpect(jsonPath(rowPath(suggested, "matchStatus")).value(contains("CONFIRMED")));
    }

    @Test
    void correction_can_be_changed_then_cancelled() throws Exception {
        correct(auto, "REJECTED").andExpect(status().isOk());
        correct(auto, "CONFIRMED").andExpect(jsonPath("$.status").value("CONFIRMED"));   // pas de doublon : mise à jour

        mockMvc.perform(delete("/products/" + ref.getId() + "/matches/" + auto.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        matches(token).andExpect(jsonPath(idPath(auto, "status")).value(contains("AUTO")));

        mockMvc.perform(delete("/products/" + ref.getId() + "/matches/" + auto.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void correction_works_from_either_side_of_the_pair() throws Exception {
        correct(auto, "REJECTED").andExpect(status().isOk());

        // Depuis le produit B, la correction s'applique aussi
        mockMvc.perform(get("/products/" + auto.getId() + "/matches").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath(idPath(ref, "status")).value(contains("REJECTED")));
    }

    @Test
    void corrections_belong_to_each_user() throws Exception {
        String other = login("match2_" + n + "@example.com");
        User otherUser = userRepo.findByEmail("match2_" + n + "@example.com").orElseThrow();
        for (Store s : new Store[]{storeA, storeB, storeC}) watchlistRepo.save(new Watchlist(otherUser, s));

        correct(auto, "REJECTED").andExpect(status().isOk());

        comparison(other)
                .andExpect(jsonPath("$.rows[*].productId", hasItem(auto.getId().intValue())));
    }

    // ── Erreurs ──────────────────────────────────────────────────────────
    @Test
    void invalid_corrections_are_refused() throws Exception {
        correct(ref, "CONFIRMED")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("lui-même")));

        correct(auto, "PEUT_ETRE").andExpect(status().isBadRequest());

        mockMvc.perform(put("/products/" + ref.getId() + "/matches/" + Long.MAX_VALUE)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void matches_require_auth_and_are_documented() throws Exception {
        mockMvc.perform(get("/products/" + ref.getId() + "/matches")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/products/{productId}/matches'].get").exists())
                .andExpect(jsonPath("$.paths['/products/{productId}/matches/{otherId}'].put").exists())
                .andExpect(jsonPath("$.paths['/products/{productId}/matches/{otherId}'].delete").exists());
    }
}
