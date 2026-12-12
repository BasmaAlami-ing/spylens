package com.spylens.auth;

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
class AuthControllerTest {

    @Autowired MockMvc mockMvc;

    private static final String REGISTER = "/auth/register";
    private static final String LOGIN    = "/auth/login";
    private static final String ME       = "/auth/me";

    private String body(String email, String pwd) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + pwd + "\"}";
    }

    @Test void register_returns201() throws Exception {
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON)
            .content(body("alice@example.com", "secret123")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.message").value("Account created successfully."));
    }

    @Test void register_409_duplicate_email() throws Exception {
        String b = body("bob@example.com", "secret123");
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(b));
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(b))
            .andExpect(status().isConflict());
    }

    @Test void register_400_invalid_email() throws Exception {
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON)
            .content(body("not-an-email", "secret123")))
            .andExpect(status().isBadRequest());
    }

    @Test void register_400_short_password() throws Exception {
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON)
            .content(body("carol@example.com", "short")))
            .andExpect(status().isBadRequest());
    }

    @Test void login_returns_jwt() throws Exception {
        String b = body("dave@example.com", "secret123");
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(b));
        mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(b))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test void login_401_wrong_password() throws Exception {
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON)
            .content(body("eve@example.com", "secret123")));
        mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
            .content(body("eve@example.com", "wrongpass")))
            .andExpect(status().isUnauthorized());
    }

    @Test void login_401_unknown_user() throws Exception {
        mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
            .content(body("ghost@example.com", "secret123")))
            .andExpect(status().isUnauthorized());
    }

    @Test void me_401_no_token() throws Exception {
        mockMvc.perform(get(ME)).andExpect(status().isUnauthorized());
    }

    @Test void me_401_bad_token() throws Exception {
        mockMvc.perform(get(ME).header("Authorization", "Bearer bad.token.here"))
            .andExpect(status().isUnauthorized());
    }

    @Test void me_200_with_valid_token() throws Exception {
        String email = "frank@example.com";
        String b = body(email, "secret123");
        mockMvc.perform(post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(b));
        String resp = mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(b))
            .andReturn().getResponse().getContentAsString();
        String token = resp.replaceAll(".*\\\"token\\\":\\\"([^\\\"]+)\\\".*", "$1");
        mockMvc.perform(get(ME).header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Logged in as: " + email));
    }
}
