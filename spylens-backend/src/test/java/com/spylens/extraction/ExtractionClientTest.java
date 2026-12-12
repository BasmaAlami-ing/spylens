package com.spylens.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ExtractionClientTest {

    private MockRestServiceServer server;
    private ExtractionClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ExtractionClient("http://localhost:8000", builder);
    }

    // -----------------------------------------------------------------------
    // extractProduct
    // -----------------------------------------------------------------------
    @Test
    void extractProduct_returns_normalized_product() throws Exception {
        ExtractionResponse expected = new ExtractionResponse(
                "https://shop.com/products/air-run",
                "Air Run", 75.5, "EUR", true,
                "https://cdn.shopify.com/air-run.jpg",
                "RunCo", "AR-42", List.of(), "shopify", "2026-01-01T00:00:00Z"
        );

        server.expect(requestTo("http://localhost:8000/extract/product"))
              .andExpect(method(org.springframework.http.HttpMethod.POST))
              .andExpect(content().contentType(MediaType.APPLICATION_JSON))
              .andRespond(withSuccess(mapper.writeValueAsString(expected), MediaType.APPLICATION_JSON));

        ExtractionResponse result = client.extractProduct("https://shop.com/products/air-run");

        assertThat(result.title()).isEqualTo("Air Run");
        assertThat(result.price()).isEqualTo(75.5);
        assertThat(result.currency()).isEqualTo("EUR");
        assertThat(result.source()).isEqualTo("shopify");
        server.verify();
    }

    @Test
    void extractProduct_404_throws_ExtractionException() {
        server.expect(requestTo("http://localhost:8000/extract/product"))
              .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.extractProduct("https://shop.com/products/unknown"))
                .isInstanceOf(ExtractionException.class)
                .satisfies(e -> assertThat(((ExtractionException) e).getStatusCode()).isEqualTo(404));
    }

    @Test
    void extractProduct_502_throws_ExtractionException() {
        server.expect(requestTo("http://localhost:8000/extract/product"))
              .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> client.extractProduct("https://shop.com/products/broken"))
                .isInstanceOf(ExtractionException.class)
                .satisfies(e -> assertThat(((ExtractionException) e).getStatusCode()).isEqualTo(502));
    }

    // -----------------------------------------------------------------------
    // extractStore
    // -----------------------------------------------------------------------
    @Test
    void extractStore_returns_list_of_products() throws Exception {
        List<ExtractionResponse> expected = List.of(
                new ExtractionResponse("https://shop.com/products/p1", "P1", 10.0, "EUR",
                        true, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z"),
                new ExtractionResponse("https://shop.com/products/p2", "P2", 20.0, "EUR",
                        false, null, null, null, List.of(), "shopify", "2026-01-01T00:00:00Z")
        );

        server.expect(requestTo("http://localhost:8000/extract/store"))
              .andExpect(method(org.springframework.http.HttpMethod.POST))
              .andRespond(withSuccess(mapper.writeValueAsString(expected), MediaType.APPLICATION_JSON));

        List<ExtractionResponse> result = client.extractStore("https://shop.com", null);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).title()).isEqualTo("P1");
        server.verify();
    }

    @Test
    void extractStore_404_throws_ExtractionException() {
        server.expect(requestTo("http://localhost:8000/extract/store"))
              .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.extractStore("https://not-shopify.com", null))
                .isInstanceOf(ExtractionException.class)
                .satisfies(e -> assertThat(((ExtractionException) e).getStatusCode()).isEqualTo(404));
    }
}
