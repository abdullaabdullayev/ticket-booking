package com.ticketbooking.event.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Set;

/** Catalog settings bound from {@code catalog.*}. */
@ConfigurationProperties(prefix = "catalog")
public record CatalogProperties(Set<String> supportedCurrencies) {

    public CatalogProperties {
        supportedCurrencies = supportedCurrencies == null ? Set.of("AZN") : Set.copyOf(supportedCurrencies);
    }
}
