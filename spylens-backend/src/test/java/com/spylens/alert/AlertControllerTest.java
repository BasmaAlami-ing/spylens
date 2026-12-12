package com.spylens.alert;

import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlertControllerTest {

    @Autowired MockMvc          mockMvc;
    @Autowired StoreRepository  storeRepo;
    @Autowired ProductRepository productRepo;

    private Long   productId;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        // Domaine unique par exécution de test pour éviter les conflits d'unicité
        String domain = "alert-test-" + System.nanoTime() + ".com";
        Store store = storeRepo.save(new Store(domain, Store.Platform.GENERIC));
        Product p   = productRepo.save(new Product(store, "Produit Test", "https://" + domain + "/p/1"));
        productId   = p.getId();

        String email = "alert_" + productId + "@example.com";
        String body  = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        token = resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private String alertBody(String type, double threshold, String channel) {
        return """
            {"productId":%d,"type":"%s","threshold":%s,"channel":"%s"}
            """.formatted(productId, type, threshold, channel);
    }

    @Test
    void create_alert_returns_201() throws Exception {
        mockMvc.perform(post("/alerts")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(alertBody("PRICE_DROP", 10.0, "EMAIL")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PRICE_DROP"))
                .andExpect(jsonPath("$.channel").value("EMAIL"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.productTitle").value("Produit Test"));
    }

    @Test
    void list_alerts_returns_created_alerts() throws Exception {
        mockMvc.perform(post("/alerts").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(alertBody("OUT_OF_STOCK", 0.0, "TELEGRAM")));

        mockMvc.perform(get("/alerts").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("OUT_OF_STOCK"))
                .andExpect(jsonPath("$[0].channel").value("TELEGRAM"));
    }

    @Test
    void deactivate_then_activate_alert() throws Exception {
        String resp = mockMvc.perform(post("/alerts").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(alertBody("PRICE_DROP", 5.0, "EMAIL")))
                .andReturn().getResponse().getContentAsString();
        Long id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(resp).get("id").asLong();

        mockMvc.perform(patch("/alerts/" + id + "/deactivate")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(patch("/alerts/" + id + "/activate")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void disabled_state_is_persisted() throws Exception {
        String resp = mockMvc.perform(post("/alerts").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(alertBody("PRICE_DROP", 10.0, "EMAIL")))
                .andReturn().getResponse().getContentAsString();
        Long id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(resp).get("id").asLong();

        mockMvc.perform(patch("/alerts/" + id + "/deactivate")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Relecture depuis la base : l'état désactivé est conservé
        mockMvc.perform(get("/alerts").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].active").value(false));
    }

    @Test
    void toggle_requires_auth() throws Exception {
        mockMvc.perform(patch("/alerts/1/deactivate"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void delete_alert_removes_it() throws Exception {
        String resp = mockMvc.perform(post("/alerts").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(alertBody("PRICE_RISE", 15.0, "EMAIL")))
                .andReturn().getResponse().getContentAsString();
        Long id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(resp).get("id").asLong();

        mockMvc.perform(delete("/alerts/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/alerts").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void create_alert_requires_auth() throws Exception {
        mockMvc.perform(post("/alerts").contentType(MediaType.APPLICATION_JSON)
                .content(alertBody("PRICE_DROP", 10.0, "EMAIL")))
                .andExpect(status().isUnauthorized());
    }
}
