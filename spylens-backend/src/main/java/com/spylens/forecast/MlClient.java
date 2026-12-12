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

    // US25 — probabilité de baisse
    public record DropRequest(List<HistoryPoint> history, String until) {}

    public record PythonReason(String feature, String text, String effect, double contribution) {}

    public record PythonDrop(
            Double probability,
            String level,
            @JsonProperty("horizon_days")       int    horizonDays,
            @JsonProperty("drop_threshold_pct") double dropThresholdPct,
            @JsonProperty("history_days")       int    historyDays,
            String reason,
            @JsonProperty("model_trained_at")   String modelTrainedAt,
            List<PythonReason> reasons) {}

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
        return post("/ml/forecast", new ForecastRequest(history, horizon, until), PythonForecast.class);
    }

    /**
     * US25 — probabilité d'une baisse d'au moins 2 % dans les 7 prochains jours (XGBoost).
     * @throws MlServiceException si le service Python est injoignable, trop lent ou répond une erreur
     */
    public PythonDrop dropProbability(List<HistoryPoint> history, String until) {
        return post("/ml/drop-probability", new DropRequest(history, until), PythonDrop.class);
    }

    private <T> T post(String uri, Object request, Class<T> type) {
        try {
            T body = restClient.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .onStatus(s -> s.isError(), (req, resp) -> {
                        throw new MlServiceException("le service Python a répondu " + resp.getStatusCode());
                    })
                    .body(type);
            if (body == null) throw new MlServiceException("réponse vide du service Python");
            return body;
        } catch (RestClientException e) {
            throw new MlServiceException("service Python injoignable (" + e.getMessage() + ")");
        }
    }
}
