package com.spylens.store;

import com.spylens.entity.Store;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * US20 — vérification d'accessibilité contre un petit serveur HTTP local
 * (aucun appel vers Internet).
 */
class StoreReachabilityCheckerTest {

    private HttpServer server;
    private final StoreReachabilityChecker checker = new StoreReachabilityChecker(2);

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private URI base() { return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"); }

    private void route(String path, int status, String body) {
        server.createContext(path, ex -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) ex.getResponseBody().write(bytes);
            ex.close();
        });
    }

    @Test
    void site_answering_200_is_reachable_and_generic() {
        route("/", 200, "<html>ok</html>");
        var r = checker.check(base());
        assertThat(r.reachable()).isTrue();
        assertThat(r.platform()).isEqualTo(Store.Platform.GENERIC);
    }

    @Test
    void shopify_catalog_is_detected() {
        route("/", 200, "<html>shop</html>");
        route("/products.json", 200, "{\"products\":[]}");
        var r = checker.check(base());
        assertThat(r.reachable()).isTrue();
        assertThat(r.platform()).isEqualTo(Store.Platform.SHOPIFY);
    }

    @Test
    void site_answering_500_is_unreachable() {
        route("/", 503, "");
        var r = checker.check(base());
        assertThat(r.reachable()).isFalse();
        assertThat(r.reason()).contains("503");
    }

    @Test
    void site_blocking_robots_with_403_is_still_accepted() {
        route("/", 403, "forbidden");
        assertThat(checker.check(base()).reachable()).isTrue();
    }

    @Test
    void closed_port_is_unreachable() throws IOException {
        int freePort;
        try (ServerSocket s = new ServerSocket(0)) { freePort = s.getLocalPort(); }
        var r = checker.check(URI.create("http://127.0.0.1:" + freePort + "/"));
        assertThat(r.reachable()).isFalse();
        assertThat(r.reason()).isEqualTo("connexion refusée");
    }

    @Test
    void unknown_domain_is_reported() {
        // .invalid est réservé (RFC 2606) : il ne se résout jamais
        var r = checker.check(URI.create("https://spylens-test.invalid/"));
        assertThat(r.reachable()).isFalse();
        assertThat(r.reason()).isEqualTo("domaine introuvable");
    }

    @Test
    void url_normalization() {
        assertThat(StoreService.normalize("WWW.Shop.com/collections/all"))
                .isEqualTo(URI.create("https://www.shop.com/"));
        assertThat(StoreService.domainOf(StoreService.normalize("http://www.shop.com")))
                .isEqualTo("shop.com");
    }
}
