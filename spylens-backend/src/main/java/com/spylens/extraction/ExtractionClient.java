package com.spylens.extraction;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Client HTTP vers le service Python d'extraction.
 *
 * <p>Configuration dans application.properties :
 * <pre>
 *   spylens.python-service.url=http://localhost:8000
 *   spylens.python-service.timeout-seconds=15
 * </pre>
 */
@Component
public class ExtractionClient {

    private final RestClient restClient;

    public ExtractionClient(
            @Value("${spylens.python-service.url:http://localhost:8000}") String baseUrl,
            RestClient.Builder builder
    ) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    /**
     * Extrait un produit depuis son URL.
     *
     * @throws ExtractionException si le service Python répond avec une erreur ou est injoignable
     */
    public ExtractionResponse extractProduct(String url) {
        try {
            return restClient.post()
                    .uri("/extract/product")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(ExtractionRequest.ofProduct(url))
                    .retrieve()
                    .onStatus(
                            status -> status.is4xxClientError() || status.is5xxServerError(),
                            (request, response) -> {
                                throw new ExtractionException(
                                        "Le service Python a répondu " + response.getStatusCode() + " pour : " + url,
                                        response.getStatusCode().value()
                                );
                            }
                    )
                    .body(ExtractionResponse.class);
        } catch (ResourceAccessException e) {
            throw new ExtractionException("Service Python injoignable : " + e.getMessage(), e);
        }
    }

    /**
     * Extrait le catalogue d'une boutique Shopify.
     *
     * @param url   URL de la boutique
     * @param limit nombre maximum de produits (null = pas de limite)
     * @throws ExtractionException si le service Python répond avec une erreur ou est injoignable
     */
    public List<ExtractionResponse> extractStore(String url, Integer limit) {
        try {
            return restClient.post()
                    .uri("/extract/store")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(ExtractionRequest.ofStore(url, limit))
                    .retrieve()
                    .onStatus(
                            status -> status.is4xxClientError() || status.is5xxServerError(),
                            (request, response) -> {
                                throw new ExtractionException(
                                        "Le service Python a répondu " + response.getStatusCode() + " pour : " + url,
                                        response.getStatusCode().value()
                                );
                            }
                    )
                    .body(new ParameterizedTypeReference<List<ExtractionResponse>>() {});
        } catch (ResourceAccessException e) {
            throw new ExtractionException("Service Python injoignable : " + e.getMessage(), e);
        }
    }
}
