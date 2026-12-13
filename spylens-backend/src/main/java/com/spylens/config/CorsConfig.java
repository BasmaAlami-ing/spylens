package com.spylens.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Origines autorisées à appeler l'API depuis un navigateur.
 *
 * <ul>
 *   <li>US26 : le dashboard web, sur une autre origine que l'API ;</li>
 *   <li>l'extension Chrome : Chrome envoie l'en-tête {@code Origin: chrome-extension://<id>} sur ses
 *       requêtes, et Spring refuse (403 « Invalid CORS request ») toute origine non déclarée. L'identifiant
 *       d'une extension non empaquetée change d'un poste à l'autre, d'où le motif
 *       {@code chrome-extension://*}. Aucun risque ajouté : l'API s'authentifie par jeton (pas de cookie),
 *       et une extension appelle de toute façon l'API grâce à ses host_permissions.</li>
 * </ul>
 *
 * <pre>
 *   spylens.cors.allowed-origins=http://localhost:5173,http://localhost:4173
 *   spylens.cors.allowed-origin-patterns=chrome-extension://*
 * </pre>
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${spylens.cors.allowed-origins:http://localhost:5173,http://localhost:4173}") String origins,
            @Value("${spylens.cors.allowed-origin-patterns:chrome-extension://*}") String patterns) {

        CorsConfiguration cfg = new CorsConfiguration();
        // Les origines exactes sont aussi des motifs valides : une seule liste suffit
        cfg.setAllowedOriginPatterns(Stream.concat(split(origins), split(patterns)).distinct().toList());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cfg.setExposedHeaders(List.of("Content-Disposition", "X-Row-Count"));   // US30 : nom et taille du fichier CSV
        cfg.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    private static Stream<String> split(String list) {
        return Arrays.stream(list.split(",")).map(String::trim).filter(s -> !s.isEmpty());
    }
}
