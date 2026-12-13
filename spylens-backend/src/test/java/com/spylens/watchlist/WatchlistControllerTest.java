package com.spylens.watchlist;

import com.spylens.extraction.ExtractionClient;
import com.spylens.extraction.ExtractionException;
import com.spylens.extraction.ExtractionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WatchlistControllerTest {

    @Autowired MockMvc mockMvc;

    // « Suivre » lit la page tout de suite : pas d'appel réel au service Python dans les tests
    @MockBean ExtractionClient extractionClient;

    private static final String REGISTER = "/auth/register";
    private static final String LOGIN    = "/auth/login";
    private static final String WATCH    = "/watchlist";

    private String register(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        return resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void follow_product_returns_201() throws Exception {
        String token = register("watch1@example.com");
        mockMvc.perform(post(WATCH)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://shop.com/products/air-run\",\"title\":\"Air Run\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alreadyFollowed").value(false))
                .andExpect(jsonPath("$.productId").isNumber());
    }

    @Test
    void follow_twice_returns_200_already_followed() throws Exception {
        String token = register("watch2@example.com");
        String body = "{\"url\":\"https://shop.com/products/sneaker\",\"title\":\"Sneaker\"}";
        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyFollowed").value(true));
    }

    @Test
    void get_watchlist_returns_followed_products() throws Exception {
        String token = register("watch3@example.com");
        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://shop.com/products/boot\",\"title\":\"Boot\"}"));
        mockMvc.perform(get(WATCH).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Boot"))
                .andExpect(jsonPath("$[0].url").value("https://shop.com/products/boot"));
    }

    @Test
    void unfollow_removes_from_watchlist() throws Exception {
        String token = register("watch4@example.com");
        String followResp = mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://shop.com/products/cap\",\"title\":\"Cap\"}"))
                .andReturn().getResponse().getContentAsString();

        // Récupérer le watchlistId depuis la liste
        String listResp = mockMvc.perform(get(WATCH).header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
        Long watchlistId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(listResp).get(0).get("watchlistId").asLong();

        mockMvc.perform(delete(WATCH + "/" + watchlistId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(WATCH).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    // ── Pages aux données démesurées (avant : erreur 500 « Data too long for column ») ──
    @Test
    void very_long_title_is_shortened_instead_of_failing() throws Exception {
        String token = register("watch-long-title@example.com");
        String longTitle = "Cafetière ".repeat(40);   // 400 caractères
        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://shop.com/products/long\",\"title\":\"" + longTitle + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(WATCH).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].title").value(org.hamcrest.Matchers.hasLength(255)))
                .andExpect(jsonPath("$[0].title").value(org.hamcrest.Matchers.endsWith("…")));
    }

    @Test
    void missing_title_and_long_url_still_works() throws Exception {
        String token = register("watch-long-url@example.com");
        String url = "https://shop.com/products/" + "a".repeat(400);
        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(WATCH).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].url").value(url))
                .andExpect(jsonPath("$[0].title").value(org.hamcrest.Matchers.hasLength(255)));
    }

    @Test
    void oversized_image_is_ignored_and_oversized_url_is_refused() throws Exception {
        String token = register("watch-long-image@example.com");
        String image = "https://cdn.shop.com/" + "i".repeat(3000) + ".jpg";
        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://shop.com/products/img\",\"title\":\"Img\",\"image\":\"" + image + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(WATCH).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$[0].image").value(org.hamcrest.Matchers.nullValue()));

        mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://shop.com/" + "u".repeat(2100) + "\",\"title\":\"Trop long\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("trop longue")));
    }

    // ── Premier prix enregistré au clic sur « Suivre » ─────────────────────
    private long followAndGetId(String token, String json) throws Exception {
        String resp = mockMvc.perform(post(WATCH).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString();
        return com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(resp).get("productId").asLong();
    }

    @Test
    void first_price_comes_from_the_server_reading_when_the_page_is_readable() throws Exception {
        String token = register("watch-first-server@example.com");
        String url = "https://cafe.example/products/aeropress";
        when(extractionClient.extractProduct(eq(url))).thenReturn(new ExtractionResponse(
                url, "Aeropress Clear", 54.0, "EUR", null, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z"));

        long id = followAndGetId(token, "{\"url\":\"" + url + "\",\"title\":\"Aeropress Clear\","
                + "\"price\":55.0,\"currency\":\"EUR\",\"inStock\":true}");

        // Même source que la relecture horaire : le prix lu par le serveur, pas celui du navigateur
        mockMvc.perform(get("/products/" + id + "/prices"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].price").value(54.0));
        mockMvc.perform(get("/products/" + id + "/events"))
                .andExpect(jsonPath("$[0].type").value("NEW_PRODUCT"));
    }

    @Test
    void first_price_comes_from_the_extension_when_the_server_is_blocked() throws Exception {
        String token = register("watch-first-browser@example.com");
        String url = "https://grand-site.example/produit/42";
        when(extractionClient.extractProduct(anyString())).thenThrow(new ExtractionException("HTTP 403", 403));

        long id = followAndGetId(token, "{\"url\":\"" + url + "\",\"title\":\"Chargeur\","
                + "\"price\":17.99,\"currency\":\"eur\",\"inStock\":true}");

        mockMvc.perform(get("/products/" + id + "/prices"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].price").value(17.99))
                .andExpect(jsonPath("$[0].currency").value("EUR"))
                .andExpect(jsonPath("$[0].inStock").value(true));
        mockMvc.perform(get("/products/" + id + "/events"))
                .andExpect(jsonPath("$[0].type").value("NEW_PRODUCT"));
    }

    @Test
    void following_again_records_the_missing_first_price() throws Exception {
        String token = register("watch-first-again@example.com");
        String url = "https://shop.example/products/sans-prix";
        // Suivi sans prix (ancienne extension, page illisible) : aucun relevé
        long id = followAndGetId(token, "{\"url\":\"" + url + "\",\"title\":\"Sans prix\"}");
        mockMvc.perform(get("/products/" + id + "/prices")).andExpect(jsonPath("$").isEmpty());

        // Nouveau clic sur « Suivre » avec le prix : le premier relevé est enregistré
        followAndGetId(token, "{\"url\":\"" + url + "\",\"title\":\"Sans prix\",\"price\":12.5,\"currency\":\"EUR\"}");
        mockMvc.perform(get("/products/" + id + "/prices"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].price").value(12.5));
    }

    @Test
    void invalid_prices_from_the_extension_are_ignored() throws Exception {
        String token = register("watch-first-invalid@example.com");
        long id = followAndGetId(token, "{\"url\":\"https://shop.example/products/negatif\",\"title\":\"X\","
                + "\"price\":-5,\"currency\":\"euros\"}");
        mockMvc.perform(get("/products/" + id + "/prices")).andExpect(jsonPath("$").isEmpty());

        long id2 = followAndGetId(token, "{\"url\":\"https://shop.example/products/devise\",\"title\":\"Y\","
                + "\"price\":9.99,\"currency\":\"euros\"}");
        mockMvc.perform(get("/products/" + id2 + "/prices"))
                .andExpect(jsonPath("$[0].price").value(9.99))
                .andExpect(jsonPath("$[0].currency").value(org.hamcrest.Matchers.nullValue()));
    }

    // ── Alertes email créées au suivi ──────────────────────────────────────
    private com.fasterxml.jackson.databind.JsonNode alertsOf(String token, long productId) throws Exception {
        String body = mockMvc.perform(get("/alerts").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
        var all = com.fasterxml.jackson.databind.json.JsonMapper.builder().build().readTree(body);
        var out = com.fasterxml.jackson.databind.json.JsonMapper.builder().build().createArrayNode();
        all.forEach(a -> { if (a.get("productId").asLong() == productId) out.add(a); });
        return out;
    }

    @Test
    void following_creates_the_default_email_alerts_once() throws Exception {
        String token = register("watch-alertes-defaut@example.com");
        String body = "{\"url\":\"https://shop.example/products/alertes\",\"title\":\"Alertes\"}";
        long id = followAndGetId(token, body);

        var alerts = alertsOf(token, id);
        org.assertj.core.api.Assertions.assertThat(alerts).hasSize(3);
        java.util.List<String> types = new java.util.ArrayList<>();
        alerts.forEach(a -> { types.add(a.get("type").asText());
            org.assertj.core.api.Assertions.assertThat(a.get("channel").asText()).isEqualTo("EMAIL");
            org.assertj.core.api.Assertions.assertThat(a.get("active").asBoolean()).isTrue(); });
        org.assertj.core.api.Assertions.assertThat(types).containsExactlyInAnyOrder("PRICE_DROP", "BACK_IN_STOCK", "PRICE_ANOMALY");

        followAndGetId(token, body);   // déjà suivi : pas de nouvelles alertes
        org.assertj.core.api.Assertions.assertThat(alertsOf(token, id)).hasSize(3);
    }

    @Test
    void chosen_alerts_and_threshold_are_used() throws Exception {
        String token = register("watch-alertes-choix@example.com");
        long id = followAndGetId(token, "{\"url\":\"https://shop.example/products/choix\",\"title\":\"Choix\","
                + "\"alertTypes\":[\"PRICE_DROP\",\"OUT_OF_STOCK\"],\"dropThreshold\":5}");
        var alerts = alertsOf(token, id);
        org.assertj.core.api.Assertions.assertThat(alerts).hasSize(2);
        alerts.forEach(a -> {
            if (a.get("type").asText().equals("PRICE_DROP"))
                org.assertj.core.api.Assertions.assertThat(a.get("threshold").asDouble()).isEqualTo(5.0);
        });

        long none = followAndGetId(token, "{\"url\":\"https://shop.example/products/sans-alerte\",\"title\":\"Sans\","
                + "\"alertTypes\":[]}");
        org.assertj.core.api.Assertions.assertThat(alertsOf(token, none)).isEmpty();
    }

    @Test
    void follow_requires_authentication() throws Exception {
        mockMvc.perform(post(WATCH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://shop.com/products/x\",\"title\":\"X\"}"))
                .andExpect(status().isUnauthorized());
    }
}
