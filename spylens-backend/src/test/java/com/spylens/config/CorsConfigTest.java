package com.spylens.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * L'extension Chrome envoie {@code Origin: chrome-extension://<id>} : sans le motif dédié,
 * Spring répondait 403 « Invalid CORS request » et l'extension affichait
 * « Email ou mot de passe incorrect ».
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsConfigTest {

    private static final String EXTENSION = "chrome-extension://abcdefghijklmnopabcdefghijklmnop";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;

    private String body(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
    }

    private String registerAndLoginFrom(String origin, String email) throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body(email)))
                .andExpect(status().isCreated());
        String response = mockMvc.perform(post("/auth/login")
                        .header(HttpHeaders.ORIGIN, origin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(email)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("token").asText();
    }

    @Test
    void extension_can_log_in_and_call_protected_routes() throws Exception {
        String token = registerAndLoginFrom(EXTENSION, "extension-cors@example.com");

        mockMvc.perform(get("/watchlist")
                        .header(HttpHeaders.ORIGIN, EXTENSION)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, EXTENSION));
    }

    @Test
    void extension_preflight_is_accepted() throws Exception {
        mockMvc.perform(options("/auth/login")
                        .header(HttpHeaders.ORIGIN, EXTENSION)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, EXTENSION));
    }

    @Test
    void dashboard_origin_is_still_allowed() throws Exception {
        registerAndLoginFrom("http://localhost:5173", "dashboard-cors@example.com");
    }

    @Test
    void unknown_web_site_is_still_refused() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://site-pirate.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("pirate@example.com")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://chrome-extension.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("pirate@example.com")))
                .andExpect(status().isForbidden());
    }
}
