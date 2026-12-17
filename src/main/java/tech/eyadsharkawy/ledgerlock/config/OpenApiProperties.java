package tech.eyadsharkawy.ledgerlock.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Externalized metadata and server settings for the generated OpenAPI specification. */
@ConfigurationProperties(prefix = "ledgerlock.openapi")
public record OpenApiProperties(
    @DefaultValue("LedgerLock API") String title,
    @DefaultValue("v1") String version,
    @DefaultValue(
            "Digital wallet and utility bill-payment backend platform implementing the PayLink"
                + " specification.")
        String description,
    @DefaultValue("https://ledger-lock-api.eyadsharkawy.tech") String productionServerUrl) {}
