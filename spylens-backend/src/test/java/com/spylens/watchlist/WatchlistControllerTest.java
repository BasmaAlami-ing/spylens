package com.spylens.watchlist;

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
class WatchlistControllerTest {

    @Autowired MockMvc mockMvc;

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

    @Test
    void follow_requires_authentication() throws Exception {
        mockMvc.perform(post(WATCH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://shop.com/products/x\",\"title\":\"X\"}"))
                .andExpect(status().isUnauthorized());
    }
}
