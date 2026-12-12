package com.spylens.export;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.*;
import com.spylens.notification.AlertDispatcher;
import com.spylens.notification.EmailNotifier;
import com.spylens.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US30 — Export CSV. Utilisatrice A suit :
 *   P1 « Chaise » (boutique S1) : 129,90 € il y a 40 j, 99,90 € (rupture) il y a 3 j
 *   P2 « Canapé "Oslo"; 3 places » (S2) : 1 299,99 € il y a 10 j
 *   P3 « =HYPERLINK(...) » (S2) : 10 € il y a 1 j        ← tentative d'injection de formule
 *   P4 « Lampe » (S2) n'est PAS suivi : 50 € il y a 1 j
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExportControllerTest {

    @Autowired MockMvc                 mockMvc;
    @Autowired UserRepository          userRepo;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired WatchlistRepository     watchlistRepo;
    @Autowired AlertRepository         alertRepo;
    @Autowired ProductEventRepository  eventRepo;
    @Autowired AlertDispatcher         dispatcher;

    @MockBean EmailNotifier emailNotifier;

    private String  token;
    private User    user;
    private Store   s1, s2;
    private Product p1, p2, p3;

    @BeforeEach
    void setUp() throws Exception {
        long n = System.nanoTime();
        String email = "export_" + n + "@example.com";
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        token = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
        user = userRepo.findByEmail(email).orElseThrow();

        s1 = storeRepo.save(new Store("e1-" + n + ".com", Store.Platform.GENERIC));
        s2 = storeRepo.save(new Store("e2-" + n + ".com", Store.Platform.GENERIC));
        p1 = follow(s1, "Chaise");
        p2 = follow(s2, "Canapé \"Oslo\"; 3 places");
        p3 = follow(s2, "=HYPERLINK(\"http://pirate.example\")");
        Product p4 = productRepo.save(new Product(s2, "Lampe", "https://" + s2.getDomain() + "/lampe"));

        snap(p1, "129.90", true, 40);
        snap(p1, "99.90", false, 3);
        snap(p2, "1299.99", true, 10);
        snap(p3, "10.00", true, 1);
        snap(p4, "50.00", true, 1);
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private Product follow(Store s, String title) {
        Product p = productRepo.save(new Product(s, title, "https://" + s.getDomain() + "/p/" + Math.abs(title.hashCode())));
        watchlistRepo.save(new Watchlist(user, p));
        return p;
    }

    private void snap(Product p, String price, boolean inStock, int daysAgo) {
        PriceSnapshot s = new PriceSnapshot(p, new BigDecimal(price), "EUR", inStock);
        s.setCollectedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        snapshotRepo.save(s);
    }

    private MvcResult csv(String path) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
    }

    private static String text(MvcResult r) {
        return new String(r.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    private static List<String> lines(MvcResult r) {
        return Arrays.asList(text(r).replace("﻿", "").split("\r\n"));
    }

    // ── Format Excel ─────────────────────────────────────────────────────
    @Test
    void prices_csv_is_excel_ready() throws Exception {
        MvcResult r = csv("/exports/prices.csv");
        byte[] bytes = r.getResponse().getContentAsByteArray();
        assertThat(Arrays.copyOf(bytes, 3)).containsExactly(0xEF, 0xBB, 0xBF);          // BOM UTF-8
        assertThat(r.getResponse().getContentType()).startsWith("text/csv");
        assertThat(r.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .isEqualTo("attachment; filename=\"spylens-prix-" + LocalDate.now(ZoneId.of("Europe/Paris")) + ".csv\"");
        assertThat(r.getResponse().getHeader("X-Row-Count")).isEqualTo("4");

        List<String> lines = lines(r);
        assertThat(lines.get(0)).isEqualTo("Date;Produit;Boutique;Prix;Devise;Stock;URL");
        assertThat(lines).hasSize(5);                                                  // en-tête + 4 relevés
        assertThat(text(r)).contains(";1299,99;EUR;En stock;")                          // virgule décimale
                           .contains(";99,90;EUR;Rupture;")
                           .doesNotContain("Lampe");                                    // produit non suivi
        assertThat(lines.get(1)).matches("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2};.*");      // date jj/mm/aaaa hh:mm
    }

    @Test
    void special_characters_and_formulas_are_safe() throws Exception {
        String content = text(csv("/exports/prices.csv"));
        assertThat(content).contains("\"Canapé \"\"Oslo\"\"; 3 places\"");             // ; et " échappés, accents
        assertThat(content).contains("\"'=HYPERLINK(\"\"http://pirate.example\"\")\""); // formule neutralisée
        assertThat(content).doesNotContain(";=HYPERLINK");
    }

    // ── Le filtre choisi est respecté ────────────────────────────────────
    @Test
    void period_filter() throws Exception {
        assertThat(lines(csv("/exports/prices.csv?days=7"))).hasSize(3);    // 99,90 (J-3) + =HYPERLINK (J-1)
        assertThat(lines(csv("/exports/prices.csv?days=30"))).hasSize(4);
        assertThat(lines(csv("/exports/prices.csv?days=90"))).hasSize(5);
    }

    @Test
    void product_and_store_filters() throws Exception {
        List<String> onlyChair = lines(csv("/exports/prices.csv?productId=" + p1.getId()));
        assertThat(onlyChair).hasSize(3).allMatch(l -> l.startsWith("Date") || l.contains(";Chaise;"));

        List<String> onlyS2 = lines(csv("/exports/prices.csv?storeId=" + s2.getId()));
        assertThat(onlyS2).hasSize(3).noneMatch(l -> l.contains(";Chaise;"));

        assertThat(lines(csv("/exports/prices.csv?storeId=" + s2.getId() + "&days=7"))).hasSize(2);
    }

    @Test
    void count_matches_the_file() throws Exception {
        mockMvc.perform(get("/exports/prices/count?storeId=" + s2.getId()).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.rows").value(2));
        mockMvc.perform(get("/exports/prices/count?days=7").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.rows").value(2));
    }

    // ── Historique des alertes ───────────────────────────────────────────
    @Test
    void alerts_csv_respects_filters() throws Exception {
        alertRepo.save(new Alert(user, p1, Alert.AlertType.PRICE_DROP, BigDecimal.ZERO, Alert.Channel.EMAIL));
        alertRepo.save(new Alert(user, p1, Alert.AlertType.OUT_OF_STOCK, null, Alert.Channel.EMAIL));
        dispatcher.dispatch(eventRepo.save(new ProductEvent(p1, ProductEvent.EventType.PRICE_DROP,
                new BigDecimal("129.90"), new BigDecimal("99.90"))));
        dispatcher.dispatch(eventRepo.save(new ProductEvent(p1, ProductEvent.EventType.OUT_OF_STOCK, null, null)));

        MvcResult all = csv("/exports/alerts.csv");
        assertThat(all.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("spylens-alertes-");
        List<String> lines = lines(all);
        assertThat(lines.get(0)).isEqualTo("Date;Produit;Boutique;Type;Ancien prix;Nouveau prix;Variation (%);Devise;Canal;Envoyée");
        assertThat(lines).hasSize(3);
        assertThat(text(all)).contains(";Baisse de prix;129,90;99,90;-23,1;EUR;Email;Oui");

        assertThat(lines(csv("/exports/alerts.csv?type=OUT_OF_STOCK"))).hasSize(2)
                .anyMatch(l -> l.contains(";Rupture de stock;"));
    }

    // ── Sécurité et documentation ────────────────────────────────────────
    @Test
    void errors_auth_and_docs() throws Exception {
        mockMvc.perform(get("/exports/prices.csv?days=0").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("période")));
        mockMvc.perform(get("/exports/prices.csv")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/exports/alerts.csv")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/exports/prices.csv'].get").exists())
                .andExpect(jsonPath("$.paths['/exports/alerts.csv'].get").exists());
    }

    /** Écrit un exemple dans target/ pour une relecture externe (lecteur CSV réglé comme Excel en français). */
    @Test
    void write_sample_file() throws Exception {
        Path out = Path.of("target", "export-sample.csv");
        Files.write(out, csv("/exports/prices.csv").getResponse().getContentAsByteArray());
        assertThat(out).exists();
    }
}
