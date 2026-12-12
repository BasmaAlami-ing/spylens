package com.spylens.store;

import com.spylens.entity.Store;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.ConnectException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Set;

/**
 * US20 — vérifie qu'une boutique répond avant de l'enregistrer
 * et détecte si c'est une boutique Shopify.
 *
 * <p>Un site est considéré comme <b>inaccessible</b> si :
 * <ul>
 *   <li>le domaine n'existe pas, la connexion est refusée ou le délai est dépassé ;</li>
 *   <li>il répond 404, 410 ou une erreur 5xx.</li>
 * </ul>
 * Les codes 401, 403, 405 et 429 signifient que le site répond mais filtre
 * les robots : il est donc accepté.
 */
@Component
public class StoreReachabilityChecker {

    private static final String USER_AGENT = "SpyLens/0.1 (+veille concurrentielle)";
    private static final Set<Integer> PROTECTED_BUT_ALIVE = Set.of(401, 403, 405, 429);

    public record Result(boolean reachable, Store.Platform platform, String reason) {
        public static Result ok(Store.Platform platform) { return new Result(true, platform, null); }
        public static Result down(String reason)         { return new Result(false, null, reason); }
    }

    private final HttpClient client;
    private final Duration   timeout;

    public StoreReachabilityChecker(
            @Value("${spylens.store-check.timeout-seconds:5}") long timeoutSeconds) {
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.client  = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public Result check(URI url) {
        // Résolution DNS d'abord : HttpClient signale sinon un domaine inexistant comme un simple délai dépassé
        try {
            InetAddress.getByName(url.getHost());
        } catch (UnknownHostException e) {
            return Result.down("domaine introuvable");
        }

        HttpResponse<Void> resp;
        try {
            resp = client.send(request(url), HttpResponse.BodyHandlers.discarding());
        } catch (HttpTimeoutException e) {   // couvre aussi HttpConnectTimeoutException
            return Result.down("délai dépassé (" + timeout.toSeconds() + " s)");
        } catch (ConnectException e) {
            return Result.down(rootCause(e) instanceof UnknownHostException
                    ? "domaine introuvable"
                    : "connexion refusée");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.down("vérification interrompue");
        } catch (Exception e) {
            return Result.down(rootCause(e) instanceof UnknownHostException
                    ? "domaine introuvable"
                    : "erreur réseau");
        }

        int status = resp.statusCode();
        boolean alive = status < 400 || PROTECTED_BUT_ALIVE.contains(status);
        if (!alive) return Result.down("le site a répondu " + status);

        boolean shopify = hasShopifyHeader(resp) || hasShopifyCatalog(url);
        return Result.ok(shopify ? Store.Platform.SHOPIFY : Store.Platform.GENERIC);
    }

    // ── Détection Shopify ────────────────────────────────────────────────
    private boolean hasShopifyHeader(HttpResponse<?> resp) {
        var h = resp.headers();
        return h.firstValue("x-shopify-stage").isPresent()
                || h.firstValue("x-shopid").isPresent()
                || h.firstValue("powered-by").map(v -> v.toLowerCase().contains("shopify")).orElse(false);
    }

    private boolean hasShopifyCatalog(URI url) {
        try {
            URI catalog = new URI(url.getScheme(), null, url.getHost(), url.getPort(),
                    "/products.json", "limit=1", null);
            HttpResponse<String> resp = client.send(request(catalog), HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() == 200 && resp.body().trim().startsWith("{\"products\"");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────
    private HttpRequest request(URI url) {
        return HttpRequest.newBuilder(url)
                .timeout(timeout)
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
    }

    private static Throwable rootCause(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t;
    }
}
