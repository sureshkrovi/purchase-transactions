package com.payments.transactions.client;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

class TreasuryExchangeRateClientTest {

    WireMockServer wireMock;
    TreasuryExchangeRateClient client;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        wireMock.start();
        client = new TreasuryExchangeRateClient("http://localhost:" + wireMock.port());
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    void returnsExchangeRate_whenApiRespondsWithData() {
        wireMock.stubFor(get(anyUrl())
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "data": [
                                    { "exchange_rate": "1.3500", "record_date": "2024-01-01", "currency": "Canada-Dollar" }
                                  ]
                                }
                                """)));

        Optional<BigDecimal> rate = client.getExchangeRate("Canada-Dollar", LocalDate.of(2024, 1, 15));

        assertThat(rate).isPresent();
        assertThat(rate.get()).isEqualByComparingTo("1.3500");
    }

    @Test
    void returnsEmpty_whenNoDataFound() {
        wireMock.stubFor(get(anyUrl())
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                { "data": [] }
                                """)));

        Optional<BigDecimal> rate = client.getExchangeRate("Unknown-Currency", LocalDate.of(2024, 1, 15));

        assertThat(rate).isEmpty();
    }

    @Test
    void returnsEmpty_whenApiReturnsNonSuccess() {
        wireMock.stubFor(get(anyUrl())
                .willReturn(aResponse().withStatus(500)));

        Optional<BigDecimal> rate = client.getExchangeRate("EUR", LocalDate.of(2024, 1, 15));

        assertThat(rate).isEmpty();
    }
}
