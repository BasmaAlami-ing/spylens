package com.spylens.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Sans SPYLENS_DEMO=true (valeur par défaut hors Docker), le mode démonstration est coupé. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DemoDisabledTest {

    @Autowired MockMvc mockMvc;

    @Test
    void demo_mode_is_off_by_default() throws Exception {
        String body = "{\"email\":\"demo-off@example.com\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String token = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/demo/status").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(post("/demo/products/1/price").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\": 10}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("SPYLENS_DEMO")));
    }
}
