package com.payments.transactions.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Calls the Treasury Reporting Rates of Exchange API.
 * Docs: https://fiscaldata.treasury.gov/datasets/treasury-reporting-rates-exchange/
 */
@Component
public class TreasuryExchangeRateClient {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Value("${treasury.api.base-url:https://api.fiscaldata.treasury.gov/services/api/v1/accounting/od/rates_of_exchange}")
    private String baseUrl;

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public TreasuryExchangeRateClient() {
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = new ObjectMapper();
    }

    // constructor for tests — lets us inject a custom base URL pointing at WireMock
    public TreasuryExchangeRateClient(String baseUrl) {
        this.baseUrl = baseUrl;
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Looks up the exchange rate for the given currency on or before the purchase date,
     * going back at most 6 months. Returns empty if nothing found.
     */
    public Optional<BigDecimal> getExchangeRate(String currency, LocalDate purchaseDate) {
        LocalDate sixMonthsBack = purchaseDate.minusMonths(6);

        String url = UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("fields", "exchange_rate,record_date,currency")
                .queryParam("filter", "currency:eq:" + currency
                        + ",record_date:lte:" + purchaseDate.format(DATE_FORMAT)
                        + ",record_date:gte:" + sixMonthsBack.format(DATE_FORMAT))
                .queryParam("sort", "-record_date")   // most recent first
                .queryParam("page[size]", "1")
                .build()
                .toUriString();

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                return Optional.empty();
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode data = root.path("data");

            if (data.isEmpty()) {
                return Optional.empty();
            }

            String rateStr = data.get(0).path("exchange_rate").asText();
            return Optional.of(new BigDecimal(rateStr));

        } catch (Exception e) {
            throw new RuntimeException("Failed to reach Treasury exchange rate API: " + e.getMessage(), e);
        }
    }
}
