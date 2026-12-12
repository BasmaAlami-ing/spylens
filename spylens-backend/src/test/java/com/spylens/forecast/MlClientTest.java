package com.spylens.forecast;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** US24 — échange JSON avec le service Python (snake_case), sans réseau réel. */
class MlClientTest {

    private MockRestServiceServer server;
    private MlClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8000");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new MlClient(builder.build());
    }

    @Test
    void sends_history_and_reads_snake_case_answer() {
        server.expect(requestTo("http://localhost:8000/ml/forecast"))
              .andExpect(method(HttpMethod.POST))
              .andExpect(jsonPath("$.history[0].date").value("2026-12-01T08:00:00Z"))
              .andExpect(jsonPath("$.history[0].price").value(129.9))
              .andExpect(jsonPath("$.horizon").value(7))
              .andExpect(jsonPath("$.until").value("2026-12-12"))
              .andRespond(withSuccess("""
                      {"method": "ARIMA(0,1,1)+dérive", "horizon": 7, "last_price": 129.9,
                       "last_date": "2026-12-12", "naive": 129.9, "history_days": 12, "reason": null,
                       "points": [{"date": "2026-12-13", "price": 129.0, "lower": 127.0, "upper": 131.0}]}""",
                      MediaType.APPLICATION_JSON));

        MlClient.PythonForecast f = client.forecast(
                List.of(new MlClient.HistoryPoint("2026-12-01T08:00:00Z", 129.9)), 7, "2026-12-12");

        assertThat(f.method()).isEqualTo("ARIMA(0,1,1)+dérive");
        assertThat(f.lastPrice()).isEqualTo(129.9);
        assertThat(f.historyDays()).isEqualTo(12);
        assertThat(f.points()).hasSize(1);
        assertThat(f.points().get(0).lower()).isEqualTo(127.0);
        server.verify();
    }

    @Test
    void drop_probability_reads_snake_case_answer() {
        server.expect(requestTo("http://localhost:8000/ml/drop-probability"))
              .andExpect(method(HttpMethod.POST))
              .andExpect(jsonPath("$.until").value("2026-12-12"))
              .andRespond(withSuccess("""
                      {"probability": 0.42, "level": "MOYENNE", "horizon_days": 7, "drop_threshold_pct": 2.0,
                       "history_days": 30, "reason": null, "model_trained_at": "2026-12-12T21:32:00Z",
                       "reasons": [{"feature": "dow", "text": "aujourd'hui : jeudi", "effect": "HAUSSE", "contribution": 0.3}]}""",
                      MediaType.APPLICATION_JSON));

        MlClient.PythonDrop d = client.dropProbability(
                List.of(new MlClient.HistoryPoint("2026-12-01T08:00:00Z", 50)), "2026-12-12");

        assertThat(d.probability()).isEqualTo(0.42);
        assertThat(d.horizonDays()).isEqualTo(7);
        assertThat(d.modelTrainedAt()).isEqualTo("2026-12-12T21:32:00Z");
        assertThat(d.reasons().get(0).text()).isEqualTo("aujourd'hui : jeudi");
    }

    @Test
    void python_error_becomes_ml_service_exception() {
        server.expect(requestTo("http://localhost:8000/ml/forecast")).andRespond(withServerError());

        assertThatThrownBy(() -> client.forecast(List.of(new MlClient.HistoryPoint("2026-12-01", 10)), 7, null))
                .isInstanceOf(MlServiceException.class)
                .hasMessageContaining("Service de prévision indisponible");
    }
}
