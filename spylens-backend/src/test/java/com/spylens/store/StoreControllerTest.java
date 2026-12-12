package com.spylens.store;

import com.spylens.entity.Store;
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

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US20 — Ajouter une boutique concurrente.
 * La vérification réseau est simulée : aucun appel vers Internet.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StoreControllerTest {

    @Autowired MockMvc         mockMvc;
    @Autowired StoreRepository storeRepo;

    @MockBean StoreReachabilityChecker checker;

    private String token;
    private String domain;

    @BeforeEach
    void setUp() throws Exception {
        long n = System.nanoTime();
        domain = "shop-" + n + ".com";

        String body = "{\"email\":\"stores_" + n + "@example.com\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        token = resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        when(checker.check(any())).thenReturn(StoreReachabilityChecker.Result.ok(Store.Platform.GENERIC));
    }

    private org.springframework.test.web.servlet.ResultActions addStore(String url) throws Exception {
        return mockMvc.perform(post("/stores")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"" + url + "\"}"));
    }

    @Test
    void add_store_returns_201_and_appears_in_list() throws Exception {
        when(checker.check(any())).thenReturn(StoreReachabilityChecker.Result.ok(Store.Platform.SHOPIFY));

        addStore("https://www." + domain + "/collections/all")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.domain").value(domain))
                .andExpect(jsonPath("$.url").value("https://" + domain))
                .andExpect(jsonPath("$.platform").value("SHOPIFY"))
                .andExpect(jsonPath("$.addedAt").exists());

        mockMvc.perform(get("/stores").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].domain").value(domain));

        verify(checker).check(URI.create("https://www." + domain + "/"));
    }

    @Test
    void unreachable_store_is_rejected_with_message() throws Exception {
        when(checker.check(any())).thenReturn(StoreReachabilityChecker.Result.down("domaine introuvable"));

        addStore("https://" + domain)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Site inaccessible")))
                .andExpect(jsonPath("$.message").value(containsString("domaine introuvable")));

        assertThat(storeRepo.existsByDomain(domain)).isFalse();
        mockMvc.perform(get("/stores").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void domain_without_scheme_is_accepted() throws Exception {
        addStore(domain)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.domain").value(domain));
    }

    @Test
    void invalid_url_is_rejected_without_network_call() throws Exception {
        addStore("pas une url")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("URL invalide")));

        mockMvc.perform(post("/stores").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest());

        verify(checker, never()).check(any());
    }

    @Test
    void same_store_twice_returns_409() throws Exception {
        addStore("https://" + domain).andExpect(status().isCreated());

        addStore("http://www." + domain + "/autre-page")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("déjà")));

        mockMvc.perform(get("/stores").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void remove_store_takes_it_out_of_the_list() throws Exception {
        String resp = addStore("https://" + domain).andReturn().getResponse().getContentAsString();
        long id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(resp).get("id").asLong();

        mockMvc.perform(delete("/stores/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/stores").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(delete("/stores/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void following_a_product_adds_its_store() throws Exception {
        mockMvc.perform(post("/watchlist").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://" + domain + "/products/chaise\",\"title\":\"Chaise\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/stores").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[*].domain", hasItem(domain)));

        // Le produit suivi reste seul dans la liste de surveillance produits
        mockMvc.perform(get("/watchlist").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void stores_require_auth() throws Exception {
        mockMvc.perform(get("/stores")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/stores").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://" + domain + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void stores_endpoints_are_documented() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/stores'].post").exists())
                .andExpect(jsonPath("$.paths['/stores'].get").exists())
                .andExpect(jsonPath("$.paths['/stores/{id}'].delete").exists());
    }
}
