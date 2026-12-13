package com.spylens.notification;

import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** POST /alerts/test-email : envoie un email de test à l'utilisateur connecté. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.mail.password=mot-de-passe-application-factice")
class TestEmailControllerTest {

    @Autowired MockMvc mockMvc;
    @MockBean JavaMailSender mailSender;   // jamais de vrai serveur SMTP dans les tests

    private String token(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString();
        return resp.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void sends_an_html_test_email_to_the_logged_in_user() throws Exception {
        String token = token("test-mail@example.com");

        mockMvc.perform(post("/alerts/test-email").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("test-mail@example.com")));

        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        MimeMessage sent = captor.getValue();
        assertThat(sent.getAllRecipients()[0].toString()).isEqualTo("test-mail@example.com");
        assertThat(sent.getSubject()).startsWith("[Test]");
    }

    @Test
    void smtp_failure_is_reported_with_a_clear_message() throws Exception {
        String token = token("test-mail-ko@example.com");
        doThrow(new MailSendException("Authentication failed")).when(mailSender).send(any(MimeMessage.class));

        mockMvc.perform(post("/alerts/test-email").header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Authentication failed")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("MAIL_PASSWORD")));
    }

    @Test
    void refused_gmail_password_is_explained() throws Exception {
        String token = token("test-mail-auth@example.com");
        doThrow(new org.springframework.mail.MailAuthenticationException("535-5.7.8 Username and Password not accepted"))
                .when(mailSender).send(any(MimeMessage.class));

        mockMvc.perform(post("/alerts/test-email").header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("mot de passe d'application")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("apppasswords")));
    }

    @Test
    void requires_authentication() throws Exception {
        mockMvc.perform(post("/alerts/test-email")).andExpect(status().isUnauthorized());
    }
}
