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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** US24 — route /products/{id}/forecast, service Python simulé. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForecastControllerTest {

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
        Store store = storeRepo.save(new Store("forecast-" + n + ".com", Store.Platform.GENERIC));
        product = productRepo.save(new Product(store, "Casque", "https://forecast-" + n + ".com/p/1"));

        String body = "{\"email\":\"forecast_" + n + "@example.com\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        token = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private void snapshots(double... prices) {
        Instant start = Instant.now().minus(prices.length, ChronoUnit.DAYS);
        for (int i = 0; i < prices.length; i++) {
            PriceSnapshot s = new PriceSnapshot(product, BigDecimal.valueOf(prices[i]), "EUR", true);
            s.setCollectedAt(start.plus(i, ChronoUnit.DAYS));
            snapshotRepo.save(s);
        }
    }

    private static MlClient.PythonForecast pythonForecast(double last, double... points) {
        List<MlClient.PythonPoint> pts = new ArrayList<>();
        for (int i = 0; i < points.length; i++) {
            pts.add(new MlClient.PythonPoint("2026-12-" + (13 + i), points[i], points[i] - 2, points[i] + 2));
        }
        return new MlClient.PythonForecast("ARIMA(0,1,1)+dérive", points.length, last, "2026-12-12", last, 30, null, pts);
    }

    private org.springframework.test.web.servlet.ResultActions get_forecast() throws Exception {
        return mockMvc.perform(get("/products/" + product.getId() + "/forecast").header("Authorization", "Bearer " + token));
    }

    @Test
    void returns_7_day_forecast_with_naive_and_trend() throws Exception {
        snapshots(130, 129, 128.5);
        when(mlClient.forecast(anyList(), eq(7), anyString()))
                .thenReturn(pythonForecast(128.5, 128, 127.5, 127, 126.5, 126, 125.5, 124.0));

        get_forecast()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points.length()").value(7))
                .andExpect(jsonPath("$.method").value("ARIMA(0,1,1)+dérive"))
                .andExpect(jsonPath("$.naive").value(128.5))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.expectedChangePct").value(-3.5))   // 124 / 128,5 - 1
                .andExpect(jsonPath("$.trend").value("BAISSE"))
                .andExpect(jsonPath("$.points[0].lower").value(126.0));

        // Tout l'historique est envoyé, dans l'ordre chronologique
        verify(mlClient).forecast(argThat(h -> h.size() == 3 && h.get(0).price() == 130 && h.get(2).price() == 128.5),
                eq(7), anyString());
    }

    @Test
    void small_change_is_a_stable_trend() throws Exception {
        snapshots(100, 100);
        when(mlClient.forecast(anyList(), anyInt(), anyString()))
                .thenReturn(pythonForecast(100, 100, 100.2, 100.3, 100.4, 100.5, 100.5, 100.5));
        get_forecast().andExpect(jsonPath("$.trend").value("STABLE"));
    }

    @Test
    void python_down_gives_503_with_clear_message() throws Exception {
        snapshots(100, 101);
        when(mlClient.forecast(anyList(), anyInt(), anyString()))
                .thenThrow(new MlServiceException("service Python injoignable (Connection refused)"));

        get_forecast()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("Service de prévision indisponible")));
    }

    @Test
    void product_without_snapshots_or_unknown_gives_404() throws Exception {
        get_forecast()
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Aucun relevé")));
        mockMvc.perform(get("/products/" + Long.MAX_VALUE + "/forecast").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        verifyNoInteractions(mlClient);
    }

    @Test
    void forecast_requires_auth_and_is_documented() throws Exception {
        mockMvc.perform(get("/products/" + product.getId() + "/forecast")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/products/{productId}/forecast'].get").exists());
    }
}
