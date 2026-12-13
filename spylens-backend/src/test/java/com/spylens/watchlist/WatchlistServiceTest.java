package com.spylens.watchlist;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WatchlistServiceTest {

    @Test
    void domain_is_read_even_when_the_address_contains_special_characters() {
        // Adresse réelle Fnac : java.net.URI refuse « | », et l'adresse entière devenait le nom de boutique
        assertThat(WatchlistService.extractDomain(
                "https://www.fnac.com/Pack-Chargeur/a21370282/w-4#int=S:Suggestion|FA|48966|21370282|BL11|L1"))
                .isEqualTo("fnac.com");
    }

    @Test
    void domain_drops_www_port_credentials_and_case() {
        assertThat(WatchlistService.extractDomain("https://WWW.Maxicoffee.com/cafetiere-p-1.html")).isEqualTo("maxicoffee.com");
        assertThat(WatchlistService.extractDomain("http://localhost:5173/demo/index.html")).isEqualTo("localhost");
        assertThat(WatchlistService.extractDomain("https://user:pass@shop.example:8443/p?x=1")).isEqualTo("shop.example");
        assertThat(WatchlistService.extractDomain("https://3fe.com/products/aeropress-clear")).isEqualTo("3fe.com");
    }

    @Test
    void currency_must_be_a_three_letter_code() {
        assertThat(WatchlistService.currencyCode("eur")).isEqualTo("EUR");
        assertThat(WatchlistService.currencyCode(" USD ")).isEqualTo("USD");
        assertThat(WatchlistService.currencyCode("euros")).isNull();
        assertThat(WatchlistService.currencyCode("€")).isNull();
        assertThat(WatchlistService.currencyCode(null)).isNull();
    }
}
