package com.spylens.notification;

import com.spylens.entity.ProductEvent.EventType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class AlertEmailTest {

    private AlertEmail.Data data(EventType type, String oldV, String newV, String image) {
        return new AlertEmail.Data(type, "Casque Sony WH-1000XM5 Noir", "techmarket.example",
                "http://localhost:5173/demo/techmarket/casque.html", image,
                oldV == null ? null : new BigDecimal(oldV), newV == null ? null : new BigDecimal(newV),
                "EUR", new BigDecimal("5"), "http://localhost:5173/#prices?product=16&days=30");
    }

    @Test
    void price_drop_email_shows_both_prices_and_the_change() {
        AlertEmail mail = AlertEmail.forEvent("alice@example.com", data(EventType.PRICE_DROP, "339.99", "299.99", null));

        assertThat(mail.to()).isEqualTo("alice@example.com");
        assertThat(mail.subject()).isEqualTo("📉 Baisse de prix : Casque Sony WH-1000XM5 Noir");
        assertThat(mail.text())
                .contains("Le prix est passé de 339,99 € à 299,99 € (−11,8 %).")
                .contains("http://localhost:5173/#prices?product=16&days=30")
                .contains("baisse de prix d'au moins 5 %");
        assertThat(mail.html())
                .contains("339,99 €").contains("299,99 €").contains("−11,8 %")
                .contains("Voir dans SpyLens")
                .contains("href=\"http://localhost:5173/#prices?product=16&amp;days=30\"");
    }

    @Test
    void stock_and_anomaly_emails_explain_the_change() {
        assertThat(AlertEmail.forEvent("a@b.c", data(EventType.OUT_OF_STOCK, null, "329.99", null)).text())
                .contains("n'est plus disponible");
        assertThat(AlertEmail.forEvent("a@b.c", data(EventType.PRICE_ANOMALY, "674.00", "64.90", null)).text())
                .contains("anormalement bas").contains("−90,4 %");
        assertThat(AlertEmail.forEvent("a@b.c", data(EventType.PRICE_RISE, "329.90", "344.90", null)).subject())
                .startsWith("📈 Hausse de prix");
    }

    @Test
    void local_images_are_left_out_and_titles_are_escaped() {
        AlertEmail local = AlertEmail.forEvent("a@b.c", data(EventType.PRICE_DROP, "10", "9", "http://localhost:5173/demo/img/casque.svg"));
        assertThat(local.html()).doesNotContain("<img");   // Gmail ne pourrait pas l'afficher

        AlertEmail remote = AlertEmail.forEvent("a@b.c", data(EventType.PRICE_DROP, "10", "9", "https://cdn.shop.com/casque.jpg"));
        assertThat(remote.html()).contains("<img src=\"https://cdn.shop.com/casque.jpg\"");

        AlertEmail.Data evil = new AlertEmail.Data(EventType.PRICE_DROP, "<script>alert(1)</script>", "x.com", "https://x.com",
                null, new BigDecimal("10"), new BigDecimal("9"), "EUR", null, "http://localhost:5173/");
        assertThat(AlertEmail.forEvent("a@b.c", evil).html())
                .doesNotContain("<script>").contains("&lt;script&gt;");
    }

    @Test
    void test_email_is_marked_as_a_test() {
        AlertEmail mail = AlertEmail.test("alice@example.com", "http://localhost:5173/");
        assertThat(mail.subject()).startsWith("[Test] 📉 Baisse de prix");
        assertThat(mail.html()).contains("Email de test");
        assertThat(mail.text()).contains("votre configuration d'envoi fonctionne");
    }
}
