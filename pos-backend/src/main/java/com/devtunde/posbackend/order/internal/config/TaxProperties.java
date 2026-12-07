package com.devtunde.posbackend.order.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.tax")
public record TaxProperties(double vatRate) {
}
