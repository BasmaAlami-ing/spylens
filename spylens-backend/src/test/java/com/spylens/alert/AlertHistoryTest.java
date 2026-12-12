package com.spylens.alert;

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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US29 — Historique des alertes. Les changements passent par AlertDispatcher, comme avec le planificateur.
 *   Utilisatrice A : P1 Chaise (129,90 €) alerte baisse EMAIL + alerte hausse EMAIL désactivée ;
 *                    P2 Table (250 €) alerte rupture EMAIL + alerte baisse TELEGRAM.
 *   Utilisateur B : P1 alerte baisse EMAIL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlertHistoryTest {

    @Autowired MockMvc                     mockMvc;
    @Autowired AlertDispatcher             dispatcher;
    @Autowired UserRepository              userRepo;
    @Autowired StoreRepository             storeRepo;
    @Autowired ProductRepository           productRepo;
    @Autowired PriceSnapshotRepository     snapshotRepo;
    @Autowired AlertRepository             alertRepo;
    @Autowired ProductEventRepository      eventRepo;
    @Autowired AlertNotificationRepository notificationRepo;

    @MockBean EmailNotifier emailNotifier;

    private String  tokenA, tokenB;
    private Product p1, p2;
    private Alert   dropEmailA;

    @BeforeEach
    void setUp() throws Exception {
        long n = System.nanoTime();
        tokenA = login("hist_a_" + n + "@example.com");
        tokenB = login("hist_b_" + n + "@example.com");
        User a = userRepo.findByEmail("hist_a_" + n + "@example.com").orElseThrow();
        User b = userRepo.findByEmail("hist_b_" + n + "@example.com").orElseThrow();

        Store store = storeRepo.save(new Store("hist-" + n + ".com", Store.Platform.GENERIC));
        p1 = productRepo.save(new Product(store, "Chaise", "https://hist-" + n + ".com/chaise"));
        p2 = productRepo.save(new Product(store, "Table", "https://hist-" + n + ".com/table"));
        snapshotRepo.save(new PriceSnapshot(p1, new BigDecimal("129.90"), "EUR", true));
        snapshotRepo.save(new PriceSnapshot(p2, new BigDecimal("250.00"), "EUR", true));

        dropEmailA = alertRepo.save(new Alert(a, p1, Alert.AlertType.PRICE_DROP, BigDecimal.ZERO, Alert.Channel.EMAIL));
        Alert riseOff = new Alert(a, p1, Alert.AlertType.PRICE_RISE, BigDecimal.ZERO, Alert.Channel.EMAIL);
        riseOff.setActive(false);
        alertRepo.save(riseOff);
        alertRepo.save(new Alert(a, p2, Alert.AlertType.OUT_OF_STOCK, null, Alert.Channel.EMAIL));
        alertRepo.save(new Alert(a, p2, Alert.AlertType.PRICE_DROP, BigDecimal.ZERO, Alert.Channel.TELEGRAM));
        alertRepo.save(new Alert(b, p1, Alert.AlertType.PRICE_DROP, BigDecimal.ZERO, Alert.Channel.EMAIL));
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private String login(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    /** Enregistre l'événement puis le distribue, comme ChangeDetector. */
    private ProductEvent change(Product p, ProductEvent.EventType type, String oldV, String newV) {
        ProductEvent e = eventRepo.save(new ProductEvent(p, type,
                oldV == null ? null : new BigDecimal(oldV), newV == null ? null : new BigDecimal(newV)));
        dispatcher.dispatch(e);
        return e;
    }

    private ResultActions history(String token, String query) throws Exception {
        return mockMvc.perform(get("/alerts/history" + query).header("Authorization", "Bearer " + token));
    }

    // ── Enregistrement ───────────────────────────────────────────────────
    @Test
    void triggered_alert_is_recorded_with_old_and_new_price() throws Exception {
        change(p1, ProductEvent.EventType.PRICE_DROP, "129.90", "99.90");

        history(tokenA, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].productTitle").value("Chaise"))
                .andExpect(jsonPath("$.items[0].type").value("PRICE_DROP"))
                .andExpect(jsonPath("$.items[0].oldPrice").value(129.90))
                .andExpect(jsonPath("$.items[0].newPrice").value(99.90))
                .andExpect(jsonPath("$.items[0].changePct").value(-23.1))
                .andExpect(jsonPath("$.items[0].currency").value("EUR"))
                .andExpect(jsonPath("$.items[0].channel").value("EMAIL"))
                .andExpect(jsonPath("$.items[0].delivered").value(true))
                .andExpect(jsonPath("$.items[0].triggeredAt").exists());
        verify(emailNotifier, times(2)).send(any(), any());   // A et B
    }

    @Test
    void same_change_dispatched_twice_gives_one_notification_and_one_email_each() throws Exception {
        ProductEvent e = change(p1, ProductEvent.EventType.PRICE_DROP, "129.90", "99.90");
        dispatcher.dispatch(e);

        history(tokenA, "").andExpect(jsonPath("$.total").value(1));
        history(tokenB, "").andExpect(jsonPath("$.total").value(1));
        verify(emailNotifier, times(2)).send(any(), any());
    }

    @Test
    void disabled_alert_records_nothing() throws Exception {
        change(p1, ProductEvent.EventType.PRICE_RISE, "129.90", "139.90");
        history(tokenA, "").andExpect(jsonPath("$.total").value(0));
        verifyNoInteractions(emailNotifier);
    }

    @Test
    void stock_change_shows_the_last_known_price() throws Exception {
        change(p2, ProductEvent.EventType.OUT_OF_STOCK, null, null);
        history(tokenA, "")
                .andExpect(jsonPath("$.items[0].type").value("OUT_OF_STOCK"))
                .andExpect(jsonPath("$.items[0].oldPrice").value(250.0))
                .andExpect(jsonPath("$.items[0].newPrice").value(250.0))
                .andExpect(jsonPath("$.items[0].changePct").value(0.0));
    }

    @Test
    void telegram_alert_is_recorded_as_not_delivered() throws Exception {
        change(p2, ProductEvent.EventType.PRICE_DROP, "250.00", "199.00");
        history(tokenA, "")
                .andExpect(jsonPath("$.items[0].channel").value("TELEGRAM"))
                .andExpect(jsonPath("$.items[0].delivered").value(false));
        verifyNoInteractions(emailNotifier);
    }

    // ── Consultation ─────────────────────────────────────────────────────
    @Test
    void most_recent_first_and_filters_by_product_and_type() throws Exception {
        change(p1, ProductEvent.EventType.PRICE_DROP, "129.90", "99.90");     // A (EMAIL)
        change(p2, ProductEvent.EventType.OUT_OF_STOCK, null, null);          // A (EMAIL)
        change(p2, ProductEvent.EventType.PRICE_DROP, "250.00", "199.00");    // A (TELEGRAM)

        history(tokenA, "")
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[*].type", contains("PRICE_DROP", "OUT_OF_STOCK", "PRICE_DROP")))
                .andExpect(jsonPath("$.items[0].productTitle").value("Table"))        // le plus récent
                .andExpect(jsonPath("$.items[2].productTitle").value("Chaise"))
                .andExpect(jsonPath("$.products[*].title", contains("Chaise", "Table")))
                .andExpect(jsonPath("$.types", contains("OUT_OF_STOCK", "PRICE_DROP")));

        history(tokenA, "?productId=" + p2.getId())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[*].productTitle", everyItem(is("Table"))));
        history(tokenA, "?type=PRICE_DROP")
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[*].type", everyItem(is("PRICE_DROP"))));
        history(tokenA, "?productId=" + p2.getId() + "&type=OUT_OF_STOCK")
                .andExpect(jsonPath("$.total").value(1));
        // les valeurs des filtres restent complètes quand un filtre est appliqué
        history(tokenA, "?type=OUT_OF_STOCK").andExpect(jsonPath("$.types.length()").value(2));
    }

    @Test
    void pagination() throws Exception {
        change(p1, ProductEvent.EventType.PRICE_DROP, "129.90", "99.90");
        change(p2, ProductEvent.EventType.OUT_OF_STOCK, null, null);
        history(tokenA, "?size=1&page=1")
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productTitle").value("Chaise"));
    }

    @Test
    void each_user_sees_only_their_history_and_it_survives_alert_deletion() throws Exception {
        change(p1, ProductEvent.EventType.PRICE_DROP, "129.90", "99.90");
        change(p2, ProductEvent.EventType.OUT_OF_STOCK, null, null);

        history(tokenB, "").andExpect(jsonPath("$.total").value(1))
                           .andExpect(jsonPath("$.items[0].productTitle").value("Chaise"));

        mockMvc.perform(delete("/alerts/" + dropEmailA.getId()).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());
        history(tokenA, "?productId=" + p1.getId())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].alertId").value(dropEmailA.getId()));
    }

    @Test
    void errors_auth_and_docs() throws Exception {
        history(tokenA, "?size=0").andExpect(status().isBadRequest());
        history(tokenA, "?type=INCONNU").andExpect(status().isBadRequest());
        mockMvc.perform(get("/alerts/history")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs")).andExpect(jsonPath("$.paths['/alerts/history'].get").exists());
    }
}
