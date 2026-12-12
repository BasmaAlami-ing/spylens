package com.spylens.notification;

import com.spylens.entity.Alert;
import com.spylens.entity.ProductEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class EmailNotifier {

    private static final Logger log = LoggerFactory.getLogger(EmailNotifier.class);

    private final JavaMailSender mailSender;
    private final String         from;

    public EmailNotifier(JavaMailSender mailSender,
                         @Value("${spylens.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from       = from;
    }

    @Async
    public void send(Alert alert, ProductEvent event) {
        try {
            String to      = alert.getUser().getEmail();
            String subject = buildSubject(event);
            String body    = buildBody(alert, event);

            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);

            mailSender.send(msg);
            log.info("Email envoyé à {} pour l'événement {} sur « {} »",
                    to, event.getType(), event.getProduct().getTitle());

        } catch (Exception e) {
            log.error("Échec envoi email pour alerte {} : {}", alert.getId(), e.getMessage());
        }
    }

    private String buildSubject(ProductEvent event) {
        String title = event.getProduct().getTitle();
        return switch (event.getType()) {
            case PRICE_DROP    -> "📉 Baisse de prix : " + title;
            case PRICE_RISE    -> "📈 Hausse de prix : " + title;
            case OUT_OF_STOCK  -> "⚠️ Rupture de stock : " + title;
            case BACK_IN_STOCK -> "✅ Retour en stock : " + title;
            case NEW_PRODUCT   -> "🆕 Nouveau produit suivi : " + title;
            case PRICE_ANOMALY -> "⚠️ Prix anormal : " + title;
            default            -> "🔔 Alerte SpyLens : " + title;
        };
    }

    private String buildBody(Alert alert, ProductEvent event) {
        String title = event.getProduct().getTitle();
        String url   = event.getProduct().getUrl();

        String detail = switch (event.getType()) {
            case PRICE_DROP -> String.format(
                    "Le prix a baissé de %.2f → %.2f %s (-%s%%).",
                    event.getOldValue().doubleValue(),
                    event.getNewValue().doubleValue(),
                    alert.getProduct().getStore().getDomain(),
                    threshold(alert));
            case PRICE_RISE -> String.format(
                    "Le prix a augmenté de %.2f → %.2f.",
                    event.getOldValue().doubleValue(),
                    event.getNewValue().doubleValue());
            case OUT_OF_STOCK  -> "Ce produit est maintenant en rupture de stock.";
            case BACK_IN_STOCK -> "Ce produit est de nouveau disponible.";
            case NEW_PRODUCT   -> "Ce produit a été ajouté à votre liste de surveillance.";
            case PRICE_ANOMALY -> anomalyDetail(event);
            default            -> "Un changement a été détecté sur ce produit.";
        };

        return """
                Bonjour,

                SpyLens a détecté un changement sur un produit que vous suivez.

                Produit : %s
                %s

                Voir le produit : %s

                --
                SpyLens · Vous recevez cet email car vous avez configuré une alerte.
                """.formatted(title, detail, url);
    }

    /** US23 — old_value = médiane de l'historique, new_value = prix relevé. */
    private String anomalyDetail(ProductEvent event) {
        double median = event.getOldValue().doubleValue();
        double price  = event.getNewValue().doubleValue();
        long   pct    = Math.round((price - median) * 100 / median);
        boolean low   = price < median;
        return String.format(
                "Le prix relevé (%.2f) est anormalement %s par rapport à l'historique (prix habituel %.2f, écart %+d %%).%n"
                + "Il peut s'agir d'une %s.",
                price, low ? "bas" : "haut", median, pct,
                low ? "erreur de prix ou d'une promotion inhabituelle" : "erreur de prix");
    }

    private String threshold(Alert alert) {
        return alert.getThreshold() != null
                ? String.valueOf(alert.getThreshold().intValue())
                : "?";
    }
}
