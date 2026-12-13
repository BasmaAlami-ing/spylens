package com.spylens.notification;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Properties;

/**
 * Envoi SMTP d'un email déjà construit (texte + HTML).
 * {@link #deliverAsync} ne bloque pas la détection des changements ; {@link #deliver} renvoie l'erreur
 * à l'appelant (email de test).
 */
@Component
public class MailDelivery {

    private static final Logger log = LoggerFactory.getLogger(MailDelivery.class);

    private final JavaMailSender mailSender;
    private final String         from;

    public MailDelivery(JavaMailSender mailSender, @Value("${spylens.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from       = from;
    }

    /** Envoi immédiat : lève une exception si le serveur SMTP refuse ou ne répond pas. */
    public void deliver(AlertEmail email) throws Exception {
        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties()));
        MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
        helper.setFrom(from, "SpyLens");
        helper.setTo(email.to());
        helper.setSubject(email.subject());
        helper.setText(email.text(), email.html());
        mailSender.send(msg);
        log.info("Email envoyé à {} : {}", email.to(), email.subject());
    }

    @Async
    public void deliverAsync(AlertEmail email) {
        try {
            deliver(email);
        } catch (Exception e) {
            log.error("Échec envoi email à {} ({}) : {} — {}", email.to(), email.subject(),
                    MailErrors.root(e).getMessage(), MailErrors.explain(e));
        }
    }
}
