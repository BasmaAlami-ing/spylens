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
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US21 — Comparer les prix entre boutiques.
 *
 * Données : « Chaise Scandinave Oak » dans 4 boutiques.
 *   A (référence) 150 € puis 120 € en stock · B 99,90 € rupture · C 89 $ · D 50 € (hors de ma liste)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ComparisonControllerTest {

    @Autowired MockMvc                 mockMvc;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired WatchlistRepository     watchlistRepo;
    @Autowired UserRepository          userRepo;

    private String token;
    private User   user;
    private long   n;
    private Product ref;
    private String domainA, domainB, domainC, domainD;

    @BeforeEach
    void setUp() throws Exception {
        n = System.nanoTime();
        String email = "cmp_" + n + "@example.com";
        String body  = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        token = resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
        user  = userRepo.findByEmail(email).orElseThrow();

        domainA = "a-" + n + ".com"; domainB = "b-" + n + ".com";
        domainC = "c-" + n + ".com"; domainD = "d-" + n + ".com";

        Store a = myStore(domainA), b = myStore(domainB), c = myStore(domainC);
        Store d = storeRepo.save(new Store(domainD, Store.Platform.GENERIC));  // pas dans ma liste

        ref = product(a, "Chaise Scandinave Oak");
        snapshot(ref, "150.00", "EUR", true, Instant.now().minus(2, ChronoUnit.DAYS));
        snapshot(ref, "120.00", "EUR", true, Instant.now());

        snapshot(product(b, "chaise scandinave – OAK !"), "99.90", "EUR", false, Instant.now());
        snapshot(product(c, "Chaise Scandinave Oak"), "89.00", "USD", true, Instant.now());
        snapshot(product(d, "Chaise Scandinave Oak"), "50.00", "EUR", true, Instant.now());
        snapshot(product(b, "Table basse"), "40.00", "EUR", true, Instant.now());
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private Store myStore(String domain) {
        Store s = storeRepo.save(new Store(domain, Store.Platform.GENERIC));
        watchlistRepo.save(new Watchlist(user, s));
        return s;
    }

    private Product product(Store s, String title) {
        return productRepo.save(new Product(s, title, "https://" + s.getDomain() + "/p/" + title.hashCode()));
    }

    private void snapshot(Product p, String price, String currency, Boolean inStock, Instant at) {
        PriceSnapshot snap = new PriceSnapshot(p, new BigDecimal(price), currency, inStock);
        snap.setCollectedAt(at);
        snapshotRepo.save(snap);
    }

    private ResultActions compare(Long productId) throws Exception {
        return mockMvc.perform(get("/products/" + productId + "/comparison")
                .header("Authorization", "Bearer " + token));
    }

    // ── Tests ────────────────────────────────────────────────────────────
    @Test
    void lists_equivalent_products_from_my_stores_only() throws Exception {
        compare(ref.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(ref.getId()))
                .andExpect(jsonPath("$.rows.length()").value(3))
                .andExpect(jsonPath("$.rows[*].storeDomain", containsInAnyOrder(domainA, domainB, domainC)))
                .andExpect(jsonPath("$.rows[*].storeDomain", not(hasItem(domainD))))
                .andExpect(jsonPath("$.rows[*].title", not(hasItem("Table basse"))));
    }

    @Test
    void uses_latest_price_and_shows_price_and_stock() throws Exception {
        compare(ref.getId())
                .andExpect(jsonPath("$.rows[?(@.reference == true)].price").value(contains(120.0)))
                .andExpect(jsonPath("$.rows[?(@.reference == true)].inStock").value(contains(true)))
                .andExpect(jsonPath("$.rows[?(@.storeDomain == '" + domainB + "')].inStock").value(contains(false)));
    }

    @Test
    void cheapest_is_marked_in_reference_currency_and_other_currencies_flagged() throws Exception {
        compare(ref.getId())
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.mixedCurrencies").value(true))
                // 89 $ est plus bas mais dans une autre devise : il n'est pas « moins cher »
                .andExpect(jsonPath("$.rows[?(@.cheapest == true)].storeDomain").value(contains(domainB)))
                .andExpect(jsonPath("$.rows[?(@.currencyDiffers == true)].storeDomain").value(contains(domainC)));
    }

    @Test
    void rows_are_sorted_comparable_prices_first() throws Exception {
        compare(ref.getId())
                .andExpect(jsonPath("$.rows[0].storeDomain").value(domainB))   // 99,90 €
                .andExpect(jsonPath("$.rows[1].storeDomain").value(domainA))   // 120 €
                .andExpect(jsonPath("$.rows[2].storeDomain").value(domainC));  // 89 $ (autre devise)
    }

    @Test
    void product_without_price_goes_last_and_is_never_cheapest() throws Exception {
        String domainE = "e-" + n + ".com";
        product(myStore(domainE), "Chaise scandinave oak");   // aucun relevé

        compare(ref.getId())
                .andExpect(jsonPath("$.rows.length()").value(4))
                .andExpect(jsonPath("$.rows[3].storeDomain").value(domainE))
                .andExpect(jsonPath("$.rows[3].price").value(nullValue()))
                .andExpect(jsonPath("$.rows[3].cheapest").value(false));
    }

    @Test
    void single_store_has_no_cheapest_highlight() throws Exception {
        Store solo = storeRepo.save(new Store("solo-" + n + ".com", Store.Platform.GENERIC));
        Product p = product(solo, "Lampe unique " + n);
        snapshot(p, "30.00", "EUR", true, Instant.now());

        compare(p.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].reference").value(true))
                .andExpect(jsonPath("$.rows[0].cheapest").value(false))
                .andExpect(jsonPath("$.mixedCurrencies").value(false));
    }

    @Test
    void unknown_product_returns_404() throws Exception {
        compare(Long.MAX_VALUE)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Produit introuvable")));
    }

    @Test
    void comparison_requires_auth() throws Exception {
        mockMvc.perform(get("/products/" + ref.getId() + "/comparison"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void comparison_is_documented() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/products/{productId}/comparison'].get").exists());
    }
}
