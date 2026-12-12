package com.spylens.anomaly;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.entity.Store;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductEventRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import com.spylens.scheduler.ChangeDetector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** US23 — événement PRICE_ANOMALY à la détection + route /products/{id}/anomalies. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnomalyControllerTest {

    @Autowired MockMvc                 mockMvc;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired ProductEventRepository  eventRepo;
    @Autowired ChangeDetector          changeDetector;

    private Product product;
    private String  token;
    private final Instant start = Instant.now().minus(30, ChronoUnit.DAYS);

    /** 10 jours autour de 130 € puis une erreur de saisie à 12,99 €. */
    private static final double[] HISTORY = {129.9, 131.0, 128.5, 130.0, 129.0, 130.5, 129.9, 128.9, 131.5, 130.0};

    @BeforeEach
    void setUp() throws Exception {
        long n = System.nanoTime();
        Store store = storeRepo.save(new Store("anomaly-" + n + ".com", Store.Platform.GENERIC));
        product = productRepo.save(new Product(store, "Casque audio", "https://anomaly-" + n + ".com/p/casque"));

        String body = "{\"email\":\"anomaly_" + n + "@example.com\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        token = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private PriceSnapshot save(double price, int day) {
        PriceSnapshot s = new PriceSnapshot(product, BigDecimal.valueOf(price), "EUR", true);
        s.setCollectedAt(start.plus(day, ChronoUnit.DAYS));
        return snapshotRepo.save(s);
    }

    private PriceSnapshot saveHistory() {
        PriceSnapshot last = null;
        for (int i = 0; i < HISTORY.length; i++) last = save(HISTORY[i], i);
        return last;
    }

    @Test
    void anomalous_price_creates_a_price_anomaly_event() {
        PriceSnapshot previous = saveHistory();
        PriceSnapshot current  = save(12.99, HISTORY.length);   // enregistré comme le fait le planificateur

        List<ProductEvent> events = changeDetector.detect(product, previous, current);

        assertThat(events).extracting(ProductEvent::getType)
                .contains(ProductEvent.EventType.PRICE_DROP, ProductEvent.EventType.PRICE_ANOMALY);
        ProductEvent anomaly = events.stream()
                .filter(e -> e.getType() == ProductEvent.EventType.PRICE_ANOMALY).findFirst().orElseThrow();
        assertThat(anomaly.getOldValue()).isEqualByComparingTo("129.95");  // médiane de l'historique
        assertThat(anomaly.getNewValue()).isEqualByComparingTo("12.99");
        assertThat(eventRepo.findByProductIdOrderByOccurredAtDesc(product.getId()))
                .extracting(ProductEvent::getType).contains(ProductEvent.EventType.PRICE_ANOMALY);
    }

    @Test
    void normal_price_change_creates_no_anomaly_event() {
        PriceSnapshot previous = saveHistory();
        PriceSnapshot current  = save(127.0, HISTORY.length);

        assertThat(changeDetector.detect(product, previous, current))
                .extracting(ProductEvent::getType)
                .containsExactly(ProductEvent.EventType.PRICE_DROP);
    }

    @Test
    void anomalies_route_lists_flagged_prices() throws Exception {
        saveHistory();
        save(12.99, HISTORY.length);
        save(130.0, HISTORY.length + 1);

        mockMvc.perform(get("/products/" + product.getId() + "/anomalies").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.threshold").value(3.5))
                .andExpect(jsonPath("$.anomalies.length()").value(1))
                .andExpect(jsonPath("$.anomalies[0].price").value(12.99))
                .andExpect(jsonPath("$.anomalies[0].median").value(129.95))
                .andExpect(jsonPath("$.anomalies[0].direction").value("LOW"))
                .andExpect(jsonPath("$.anomalies[0].deviationPct").value(-90.0));
    }

    @Test
    void anomalies_route_errors_and_auth() throws Exception {
        mockMvc.perform(get("/products/" + product.getId() + "/anomalies"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/products/" + Long.MAX_VALUE + "/anomalies").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/products/{productId}/anomalies'].get").exists());
    }

    @Test
    void price_anomaly_alert_can_be_created() throws Exception {
        mockMvc.perform(post("/alerts").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + product.getId() + ",\"type\":\"PRICE_ANOMALY\",\"threshold\":0,\"channel\":\"EMAIL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PRICE_ANOMALY"));
    }
}
