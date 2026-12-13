package com.spylens.notification;

import com.spylens.entity.Alert;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.repository.PriceSnapshotRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * US17 — emails d'alerte (texte + HTML, voir {@link AlertEmail}).
 *
 * <p>Le contenu est construit tout de suite, dans la transaction de la détection (produit, boutique,
 * utilisateur sont encore chargeables) ; seul l'envoi SMTP part en arrière-plan.</p>
 */
@Service
public class EmailNotifier {

    private final MailDelivery            delivery;
    private final PriceSnapshotRepository snapshotRepo;
    private final String                  mailPassword;
    private final String                  dashboardUrl;

    public EmailNotifier(MailDelivery delivery,
                         PriceSnapshotRepository snapshotRepo,
                         @Value("${spring.mail.password:}") String mailPassword,
                         @Value("${spylens.dashboard.url:http://localhost:5173}") String dashboardUrl) {
        this.delivery     = delivery;
        this.snapshotRepo = snapshotRepo;
        this.mailPassword = mailPassword;
        this.dashboardUrl = dashboardUrl.replaceAll("/+$", "");
    }

    /** Vrai si un mot de passe SMTP est configuré (MAIL_PASSWORD dans .env). */
    public boolean isConfigured() {
        return mailPassword != null && !mailPassword.isBlank();
    }

    public void send(Alert alert, ProductEvent event) {
        // Sans mot de passe SMTP, l'envoi échouerait à coup sûr : l'alerte reste dans l'historique
        if (!isConfigured()) return;
        delivery.deliverAsync(build(alert, event));
    }

    /** Email de test, envoyé tout de suite : une erreur SMTP remonte à l'appelant. */
    public void sendTest(String to) throws Exception {
        delivery.deliver(AlertEmail.test(to, dashboardUrl + "/"));
    }

    AlertEmail build(Alert alert, ProductEvent event) {
        Product product = event.getProduct();
        String currency = snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId())
                .map(PriceSnapshot::getCurrency).orElse(null);
        // Rupture / retour en stock : l'événement n'a pas de prix, on montre le dernier prix relevé
        var newValue = event.getNewValue() != null ? event.getNewValue()
                : snapshotRepo.findTopByProductIdOrderByCollectedAtDesc(product.getId()).map(PriceSnapshot::getPrice).orElse(null);
        return AlertEmail.forEvent(alert.getUser().getEmail(), new AlertEmail.Data(
                event.getType(),
                product.getTitle(),
                product.getStore().getDomain(),
                product.getUrl(),
                product.getImage(),
                event.getOldValue(),
                newValue,
                currency,
                alert.getThreshold(),
                dashboardUrl + "/#prices?product=" + product.getId() + "&days=30"));
    }
}
