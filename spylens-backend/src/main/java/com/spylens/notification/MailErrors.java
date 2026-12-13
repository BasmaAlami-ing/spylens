package com.spylens.notification;

import jakarta.mail.AuthenticationFailedException;
import org.springframework.mail.MailAuthenticationException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/** Explication en français d'un échec d'envoi SMTP, avec la marche à suivre. */
public final class MailErrors {

    private MailErrors() {}

    public static String explain(Throwable e) {
        if (has(e, MailAuthenticationException.class) || has(e, AuthenticationFailedException.class)) {
            return "Gmail refuse l'identifiant ou le mot de passe d'application (MAIL_USERNAME, MAIL_PASSWORD dans .env). "
                    + "Créez un nouveau mot de passe d'application pour ce compte Gmail sur "
                    + "https://myaccount.google.com/apppasswords (la validation en deux étapes doit être activée), "
                    + "copiez les 16 lettres dans .env sans espaces, puis relancez « docker compose up -d ».";
        }
        if (has(e, UnknownHostException.class) || has(e, ConnectException.class) || has(e, SocketTimeoutException.class)) {
            return "Impossible de joindre le serveur smtp.gmail.com (port 587) : vérifiez la connexion internet "
                    + "ou le pare-feu.";
        }
        return "L'envoi a échoué : " + root(e).getMessage()
                + ". Vérifiez MAIL_USERNAME et MAIL_PASSWORD (mot de passe d'application Gmail) dans .env.";
    }

    public static Throwable root(Throwable e) {
        Throwable r = e;
        while (r.getCause() != null && r.getCause() != r) r = r.getCause();
        return r;
    }

    private static boolean has(Throwable e, Class<? extends Throwable> type) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (type.isInstance(t)) return true;
        }
        return false;
    }
}
