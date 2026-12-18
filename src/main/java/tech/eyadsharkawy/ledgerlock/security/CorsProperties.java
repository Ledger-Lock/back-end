package tech.eyadsharkawy.ledgerlock.security;

import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized CORS allowed-origin configuration for browser clients. */
@ConfigurationProperties(prefix = "ledgerlock.security.cors")
record CorsProperties(List<String> allowedOrigins) {

  // Trim whitespace and drop null or blank entries so Spring Security receives clean origins.
  CorsProperties {
    allowedOrigins =
        allowedOrigins == null
            ? List.of()
            : allowedOrigins.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
  }
}
