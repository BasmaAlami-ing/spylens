package com.spylens.notification;

import com.spylens.entity.ProductEvent.EventType;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Contenu d'un email d'alerte : objet, version texte et version HTML.
 *
 * <p>Tout est calculé à partir de valeurs simples (pas d'entité JPA) : l'email peut ensuite partir
 * dans un autre fil (envoi asynchrone) sans risque de chargement paresseux hors transaction.</p>
 *
 * <p>Le HTML est écrit pour les messageries (Gmail, Outlook) : tableaux et styles en ligne,
 * pas de CSS externe ni de JavaScript.</p>
 */
public record AlertEmail(String to, String subject, String text, String html) {

    /** Données d'une alerte, extraites de l'alerte et de l'événement au moment du déclenchement. */
    public record Data(
            EventType type,
            String productTitle,
            String storeDomain,
            String productUrl,
            String imageUrl,          // null : pas d'image
            BigDecimal oldValue,      // ancien prix (médiane pour PRICE_ANOMALY), peut être null
            BigDecimal newValue,      // nouveau prix, peut être null
            String currency,          // « EUR »… peut être null
            BigDecimal thresholdPct,  // seuil de l'alerte (baisse minimale en %), peut être null
            String dashboardLink      // lien vers la courbe du produit dans le tableau de bord
    ) {}

    private static final String NAVY  = "#1e293b";
    private static final String BLUE  = "#2563eb";
    private static final String GREEN = "#15803d";
    private static final String RED   = "#b91c1c";
    private static final String AMBER = "#b45309";

    // ── Email d'alerte ──────────────────────────────────────────────────────

    public static AlertEmail forEvent(String to, Data d) {
        return build(to, d, false);
    }

    /** Email de test : même mise en page qu'une vraie alerte, sur un exemple de baisse de prix. */
    public static AlertEmail test(String to, String dashboardUrl) {
        Data d = new Data(EventType.PRICE_DROP, "Casque Sony WH-1000XM5 Noir (exemple)", "techmarket.example",
                dashboardUrl, null, new BigDecimal("339.99"), new BigDecimal("299.99"), "EUR",
                new BigDecimal("5"), dashboardUrl);
        return build(to, d, true);
    }

    private static AlertEmail build(String to, Data d, boolean test) {
        String subject = (test ? "[Test] " : "") + icon(d.type()) + " " + headline(d.type()) + " : " + d.productTitle();
        return new AlertEmail(to, subject, text(d, test), html(d, test));
    }

    // ── Textes ──────────────────────────────────────────────────────────────

    static String icon(EventType type) {
        return switch (type) {
            case PRICE_DROP    -> "📉";
            case PRICE_RISE    -> "📈";
            case OUT_OF_STOCK  -> "⛔";
            case BACK_IN_STOCK -> "✅";
            case NEW_PRODUCT   -> "🆕";
            case PRICE_ANOMALY -> "⚠️";
            default            -> "🔔";
        };
    }

    static String headline(EventType type) {
        return switch (type) {
            case PRICE_DROP    -> "Baisse de prix";
            case PRICE_RISE    -> "Hausse de prix";
            case OUT_OF_STOCK  -> "Rupture de stock";
            case BACK_IN_STOCK -> "Retour en stock";
            case NEW_PRODUCT   -> "Nouveau produit suivi";
            case PRICE_ANOMALY -> "Prix anormal";
            default            -> "Changement détecté";
        };
    }

    /** Phrase qui explique le changement, sans mise en forme. */
    static String detail(Data d) {
        return switch (d.type()) {
            case PRICE_DROP -> d.oldValue() != null && d.newValue() != null
                    ? "Le prix est passé de " + money(d.oldValue(), d.currency()) + " à " + money(d.newValue(), d.currency())
                      + " (" + pct(d.oldValue(), d.newValue()) + ")."
                    : "Le prix a baissé.";
            case PRICE_RISE -> d.oldValue() != null && d.newValue() != null
                    ? "Le prix est passé de " + money(d.oldValue(), d.currency()) + " à " + money(d.newValue(), d.currency())
                      + " (" + pct(d.oldValue(), d.newValue()) + ")."
                    : "Le prix a augmenté.";
            case OUT_OF_STOCK  -> "Ce produit n'est plus disponible chez ce concurrent.";
            case BACK_IN_STOCK -> "Ce produit est de nouveau disponible chez ce concurrent.";
            case NEW_PRODUCT   -> "Ce produit a été ajouté à votre liste de surveillance.";
            case PRICE_ANOMALY -> d.oldValue() != null && d.newValue() != null
                    ? "Le prix relevé (" + money(d.newValue(), d.currency()) + ") est anormalement "
                      + (d.newValue().compareTo(d.oldValue()) < 0 ? "bas" : "haut")
                      + " par rapport au prix habituel (" + money(d.oldValue(), d.currency()) + ", "
                      + pct(d.oldValue(), d.newValue()) + "). Erreur de prix ou promotion inhabituelle ?"
                    : "Le prix relevé est très éloigné du prix habituel.";
            default -> "Un changement a été détecté sur ce produit.";
        };
    }

    private static String why(Data d) {
        String rule = headline(d.type()).toLowerCase(Locale.ROOT);
        if (d.type() == EventType.PRICE_DROP && d.thresholdPct() != null) {
            rule += " d'au moins " + d.thresholdPct().stripTrailingZeros().toPlainString() + " %";
        }
        return "Vous recevez cet email car vous avez créé une alerte « " + rule + " » sur ce produit. "
                + "Vous pouvez la désactiver dans l'extension SpyLens (onglet Alertes).";
    }

    private static String text(Data d, boolean test) {
        StringBuilder sb = new StringBuilder();
        if (test) sb.append("Ceci est un email de test : votre configuration d'envoi fonctionne.\n\n");
        sb.append("Bonjour,\n\n")
          .append("SpyLens a détecté un changement chez un concurrent que vous surveillez.\n\n")
          .append(headline(d.type())).append(" — ").append(d.productTitle()).append('\n')
          .append("Boutique : ").append(d.storeDomain()).append('\n')
          .append(detail(d)).append("\n\n")
          .append("Voir l'évolution du prix dans SpyLens : ").append(d.dashboardLink()).append('\n')
          .append("Voir la page du produit : ").append(d.productUrl()).append("\n\n")
          .append("--\n").append(test ? "Email de test envoyé depuis le tableau de bord SpyLens." : why(d)).append('\n');
        return sb.toString();
    }

    // ── HTML ────────────────────────────────────────────────────────────────

    private static String accent(EventType type) {
        return switch (type) {
            case PRICE_DROP, BACK_IN_STOCK -> GREEN;
            case PRICE_RISE, OUT_OF_STOCK  -> RED;
            case PRICE_ANOMALY             -> AMBER;
            default                        -> BLUE;
        };
    }

    private static String html(Data d, boolean test) {
        String accent = accent(d.type());
        String image = d.imageUrl() != null && isPublic(d.imageUrl())
                ? "<td width=\"96\" valign=\"top\" style=\"padding-right:16px\"><img src=\"" + esc(d.imageUrl())
                  + "\" width=\"96\" height=\"96\" alt=\"\" style=\"display:block;border-radius:10px;object-fit:cover;"
                  + "border:1px solid #e2e8f0\"></td>"
                : "";
        String prices = priceBlock(d, accent);
        String testBanner = test
                ? "<tr><td style=\"padding:12px 24px;background:#eff6ff;color:#1d4ed8;font-size:14px;"
                  + "border-bottom:1px solid #dbeafe\">✅ <b>Email de test</b> : votre configuration d'envoi fonctionne. "
                  + "Voici à quoi ressemblera une vraie alerte.</td></tr>"
                : "";

        return """
                <!doctype html>
                <html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <title>%s</title></head>
                <body style="margin:0;padding:0;background:#f1f5f9;font-family:Segoe UI,Arial,Helvetica,sans-serif;color:#0f172a">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f1f5f9;padding:24px 12px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0"
                       style="max-width:560px;background:#ffffff;border-radius:14px;overflow:hidden;border:1px solid #e2e8f0">
                  <tr><td style="background:%s;padding:18px 24px;color:#ffffff;font-size:20px;font-weight:700">
                    🔍 SpyLens <span style="font-weight:400;font-size:14px;color:#cbd5e1">· veille concurrentielle</span>
                  </td></tr>
                  %s
                  <tr><td style="padding:24px 24px 8px">
                    <div style="display:inline-block;padding:5px 12px;border-radius:999px;background:%s;color:#ffffff;
                                font-size:13px;font-weight:700">%s %s</div>
                  </td></tr>
                  <tr><td style="padding:8px 24px 0">
                    <table role="presentation" cellpadding="0" cellspacing="0" width="100%%"><tr>
                      %s
                      <td valign="top">
                        <div style="font-size:18px;font-weight:700;line-height:1.35">%s</div>
                        <div style="margin-top:4px;font-size:14px;color:#64748b">Chez %s</div>
                      </td>
                    </tr></table>
                  </td></tr>
                  <tr><td style="padding:16px 24px 0">%s</td></tr>
                  <tr><td style="padding:16px 24px 0;font-size:15px;line-height:1.5;color:#334155">%s</td></tr>
                  <tr><td style="padding:24px">
                    <a href="%s" style="display:inline-block;background:%s;color:#ffffff;text-decoration:none;font-weight:700;
                       font-size:15px;padding:12px 22px;border-radius:10px">Voir dans SpyLens</a>
                    <a href="%s" style="display:inline-block;margin-left:12px;color:%s;font-size:14px;text-decoration:none">
                       Page du produit →</a>
                  </td></tr>
                  <tr><td style="padding:16px 24px;background:#f8fafc;border-top:1px solid #e2e8f0;font-size:12px;
                                 line-height:1.5;color:#64748b">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(
                        esc(headline(d.type()) + " : " + d.productTitle()),
                        NAVY,
                        testBanner,
                        accent, icon(d.type()), esc(headline(d.type())),
                        image,
                        esc(d.productTitle()),
                        esc(d.storeDomain()),
                        prices,
                        esc(detail(d)),
                        esc(d.dashboardLink()), BLUE,
                        esc(d.productUrl()), BLUE,
                        esc(test ? "Email de test envoyé depuis le tableau de bord SpyLens." : why(d)));
    }

    /** Ancien prix barré → nouveau prix, et la variation en %. Vide si l'événement n'a pas de prix. */
    private static String priceBlock(Data d, String accent) {
        if (d.newValue() == null) return "";
        boolean twoPrices = d.oldValue() != null
                && (d.type() == EventType.PRICE_DROP || d.type() == EventType.PRICE_RISE || d.type() == EventType.PRICE_ANOMALY);
        String old = twoPrices
                ? "<span style=\"font-size:16px;color:#94a3b8;text-decoration:line-through;margin-right:10px\">"
                  + esc(money(d.oldValue(), d.currency())) + "</span>"
                : "";
        String change = twoPrices
                ? "<span style=\"margin-left:10px;padding:3px 8px;border-radius:6px;background:" + accent
                  + ";color:#ffffff;font-size:13px;font-weight:700\">" + esc(pct(d.oldValue(), d.newValue())) + "</span>"
                : "";
        String label = d.type() == EventType.PRICE_ANOMALY ? "Prix relevé" : "Nouveau prix";
        return "<div style=\"padding:14px 16px;border-radius:12px;background:#f8fafc;border:1px solid #e2e8f0\">"
                + "<div style=\"font-size:12px;color:#64748b;text-transform:uppercase;letter-spacing:.04em\">" + label + "</div>"
                + "<div style=\"margin-top:4px\">" + old
                + "<span style=\"font-size:26px;font-weight:800;color:" + accent + "\">" + esc(money(d.newValue(), d.currency()))
                + "</span>" + change + "</div></div>";
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    static String money(BigDecimal value, String currency) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.FRANCE);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        String symbol = currency == null ? "€" : switch (currency.toUpperCase(Locale.ROOT)) {
            case "EUR" -> "€";
            case "USD" -> "$";
            case "GBP" -> "£";
            default    -> currency.toUpperCase(Locale.ROOT);
        };
        // espace insécable fine du format français remplacée par une espace simple (lisible partout)
        return f.format(value).replace(' ', ' ').replace(' ', ' ') + " " + symbol;
    }

    static String pct(BigDecimal oldValue, BigDecimal newValue) {
        if (oldValue == null || newValue == null || oldValue.signum() == 0) return "";
        double v = (newValue.doubleValue() - oldValue.doubleValue()) * 100 / oldValue.doubleValue();
        String s = String.format(Locale.FRANCE, "%.1f", Math.abs(v)).replace(",0", "");
        return (v < 0 ? "−" : "+") + s + " %";
    }

    /** Une image sur localhost (boutiques de démonstration) ne s'afficherait pas dans Gmail. */
    private static boolean isPublic(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        return u.startsWith("https://") || (u.startsWith("http://") && !u.contains("localhost") && !u.contains("127.0.0.1"));
    }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
