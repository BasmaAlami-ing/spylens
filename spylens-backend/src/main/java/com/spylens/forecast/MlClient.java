package com.spylens.forecast;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;

/**
 * US24 — client du service Python de Machine Learning ({@code POST /ml/forecast}).
 *
 * <pre>
 *   spylens.python-service.url=http://localhost:8000
 *   spylens.ml.timeout-seconds=20     (ARIMA : environ 1 s par produit)
 * </pre>
 */
@Component
public class MlClient {

    // ── Échanges avec Python (snake_case) ────────────────────────────────
    public record HistoryPoint(String date, double price) {}

    public record ForecastRequest(List<HistoryPoint> history, int horizon, String until) {}

    public record PythonPoint(String date, double price, double lower, double upper) {}

    public record PythonForecast(
            String method,
            int horizon,
            @JsonProperty("last_price")   double lastPrice,
            @JsonProperty("last_date")    String lastDate,
            double naive,
            @JsonProperty("history_days") int historyDays,
            String reason,
            List<PythonPoint> points) {}

    private final RestClient restClient;

    @Autowired
    public MlClient(@Value("${spylens.python-service.url:http://localhost:8000}") String baseUrl,
                    @Value("${spylens.ml.timeout-seconds:20}") long timeoutSeconds,
                    RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    /** Pour les tests (serveur HTTP simulé). */
    MlClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * @throws MlServiceException si le service Python est injoignable, trop lent ou répond une erreur
     */
    public PythonForecast forecast(List<HistoryPoint> history, int horizon, String until) {
        try {
            PythonForecast body = restClient.post()
                    .uri("/ml/forecast")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ForecastRequest(history, horizon, until))
                    .retrieve()
                    .onStatus(s -> s.isError(), (req, resp) -> {
                        throw new MlServiceException("le service Python a répondu " + resp.getStatusCode());
                    })
                    .body(PythonForecast.class);
            if (body == null) throw new MlServiceException("réponse vide du service Python");
            return body;
        } catch (RestClientException e) {
            throw new MlServiceException("service Python injoignable (" + e.getMessage() + ")");
        }
    }
}
