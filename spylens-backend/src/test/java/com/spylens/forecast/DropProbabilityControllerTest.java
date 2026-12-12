package com.spylens.forecast;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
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
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** US25 — route /products/{id}/drop-probability, service Python simulé. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DropProbabilityControllerTest {

    @Autowired MockMvc                 mockMvc;
    @Autowired StoreRepository         storeRepo;
    @Autowired ProductRepository       productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;

    @MockBean MlClient mlClient;

    private Product product;
    private String  token;

    @BeforeEach
    void setUp() throws Exception {
        long n = System.nanoTime();
        Store store = storeRepo.save(new Store("drop-" + n + ".com", Store.Platform.GENERIC));
        product = productRepo.save(new Product(store, "Lampe", "https://drop-" + n + ".com/p/1"));

        String body = "{\"email\":\"drop_" + n + "@example.com\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        token = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private void snapshot(double price) {
        snapshotRepo.save(new PriceSnapshot(product, BigDecimal.valueOf(price), "EUR", true));
    }

    private ResultActions call() throws Exception {
        return mockMvc.perform(get("/products/" + product.getId() + "/drop-probability")
                .header("Authorization", "Bearer " + token));
    }

    @Test
    void returns_probability_level_and_reasons() throws Exception {
        snapshot(99.9);
        when(mlClient.dropProbability(anyList(), anyString())).thenReturn(new MlClient.PythonDrop(
                0.87, "FORTE", 7, 2.0, 30, null, "2026-12-12T21:32:00Z",
                List.of(new MlClient.PythonReason("drops_30", "4 baisses de prix sur les 30 derniers jours", "HAUSSE", 0.66),
                        new MlClient.PythonReason("dow", "aujourd'hui : jeudi", "HAUSSE", 0.31),
                        new MlClient.PythonReason("ret_7", "prix inchangé sur 7 jours", "BAISSE", -0.12))));

        call().andExpect(status().isOk())
              .andExpect(jsonPath("$.probability").value(0.87))
              .andExpect(jsonPath("$.level").value("FORTE"))
              .andExpect(jsonPath("$.horizonDays").value(7))
              .andExpect(jsonPath("$.dropThresholdPct").value(2.0))
              .andExpect(jsonPath("$.reasons.length()").value(3))
              .andExpect(jsonPath("$.reasons[0].text").value("4 baisses de prix sur les 30 derniers jours"))
              .andExpect(jsonPath("$.reasons[2].effect").value("BAISSE"));
    }

    @Test
    void short_history_has_null_probability_and_reason() throws Exception {
        snapshot(99.9);
        when(mlClient.dropProbability(anyList(), anyString())).thenReturn(new MlClient.PythonDrop(
                null, null, 7, 2.0, 3, "historique trop court (3 jours < 14)", "2026-12-12T21:32:00Z", List.of()));

        call().andExpect(status().isOk())
              .andExpect(jsonPath("$.probability").doesNotExist())
              .andExpect(jsonPath("$.reason").value(containsString("historique trop court")));
    }

    @Test
    void python_down_gives_503() throws Exception {
        snapshot(99.9);
        when(mlClient.dropProbability(anyList(), anyString()))
                .thenThrow(new MlServiceException("service Python injoignable (Connection refused)"));
        call().andExpect(status().isServiceUnavailable());
    }

    @Test
    void no_snapshot_404_no_token_401_and_documented() throws Exception {
        call().andExpect(status().isNotFound());
        verifyNoInteractions(mlClient);
        mockMvc.perform(get("/products/" + product.getId() + "/drop-probability")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/products/{productId}/drop-probability'].get").exists());
    }
}
