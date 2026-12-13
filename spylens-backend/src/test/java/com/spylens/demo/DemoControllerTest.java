package com.spylens.demo;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.Alert;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.Store;
import com.spylens.notification.EmailNotifier;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Mode démonstration : un prix simulé suit le chemin d'un vrai relevé, jusqu'à l'email. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spylens.demo.enabled=true")
class DemoControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepo;
    @Autowired StoreRepository storeRepo;
    @Autowired ProductRepository productRepo;
    @Autowired PriceSnapshotRepository snapshotRepo;
    @Autowired AlertRepository alertRepo;
    @MockBean EmailNotifier emailNotifier;

    private String token(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        return resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private Product product(String domain, double price) {
        Store store = storeRepo.save(new Store(domain, Store.Platform.GENERIC));
        Product p = productRepo.save(new Product(store, "Casque Sony WH-1000XM5 Noir", "https://" + domain + "/casque"));
        snapshotRepo.save(new PriceSnapshot(p, BigDecimal.valueOf(price), "EUR", true));
        return p;
    }

    private org.springframework.test.web.servlet.ResultActions changePrice(String token, Product p, String body) throws Exception {
        return mockMvc.perform(post("/demo/products/" + p.getId() + "/price").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void status_says_the_demo_mode_is_on() throws Exception {
        String token = token("demo-status@example.com");
        mockMvc.perform(get("/demo/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void simulated_drop_is_detected_and_triggers_the_email_alert() throws Exception {
        String token = token("demo-drop@example.com");
        Product p = product("demo-drop-" + System.nanoTime() + ".example", 319.99);
        User user = userRepo.findByEmail("demo-drop@example.com").orElseThrow();
        alertRepo.save(new Alert(user, p, Alert.AlertType.PRICE_DROP, BigDecimal.valueOf(5), Alert.Channel.EMAIL));

        changePrice(token, p, "{\"price\": 279.99}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(true))
                .andExpect(jsonPath("$.oldPrice").value(319.99))
                .andExpect(jsonPath("$.newPrice").value(279.99))
                .andExpect(jsonPath("$.events[0]").value("PRICE_DROP"))
                .andExpect(jsonPath("$.alertsSent").value(1));

        // Même chemin qu'un vrai relevé : nouveau relevé enregistré et email d'alerte envoyé
        assertThat(snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(p.getId()).orElseThrow().getPrice())
                .isEqualByComparingTo("279.99");
        verify(emailNotifier, times(1)).send(any(), any());

        // Même prix une deuxième fois : rien n'a changé, pas de nouvel email
        changePrice(token, p, "{\"price\": 279.99}")
                .andExpect(jsonPath("$.changed").value(false))
                .andExpect(jsonPath("$.alertsSent").value(0));
        verify(emailNotifier, times(1)).send(any(), any());
    }

    @Test
    void real_stores_and_invalid_prices_are_refused() throws Exception {
        String token = token("demo-refus@example.com");
        Product real = product("vraie-boutique-" + System.nanoTime() + ".com", 59.90);
        changePrice(token, real, "{\"price\": 10}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("boutiques fictives")));

        Product demo = product("demo-prix-" + System.nanoTime() + ".example", 59.90);
        changePrice(token, demo, "{\"price\": -3}").andExpect(status().isBadRequest());
        changePrice(token, demo, "{}").andExpect(status().isBadRequest());
    }

    @Test
    void requires_authentication() throws Exception {
        mockMvc.perform(post("/demo/products/1/price").contentType(MediaType.APPLICATION_JSON).content("{\"price\":1}"))
                .andExpect(status().isUnauthorized());
    }
}
