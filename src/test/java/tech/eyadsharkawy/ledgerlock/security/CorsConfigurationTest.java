package tech.eyadsharkawy.ledgerlock.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

class CorsConfigurationTest {

  private static final String LOCAL_ORIGIN = "http://localhost:4200";
  private static final String PROD_ORIGIN = "https://app.eyadsharkawy.tech";
  private static final String AUTH_LOGIN_PATH = "/api/v1/auth/login";
  private static final String HEADER_ORIGIN = "Origin";
  private static final String HEADER_ALLOW_ORIGIN = "Access-Control-Allow-Origin";

  @Test
  void buildsCorsConfigurationFromAllowedOrigins() {
    SecurityConfiguration configuration = new SecurityConfiguration();
    CorsProperties properties = new CorsProperties(List.of(LOCAL_ORIGIN, PROD_ORIGIN));

    CorsConfigurationSource source = configuration.corsConfigurationSource(properties);
    CorsConfiguration corsConfig =
        source.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", AUTH_LOGIN_PATH));

    assertNotNull(corsConfig);
    assertEquals(List.of(LOCAL_ORIGIN, PROD_ORIGIN), corsConfig.getAllowedOrigins());
    assertEquals(
        List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"),
        corsConfig.getAllowedMethods());
    assertEquals(
        List.of("Authorization", "Content-Type", "Idempotency-Key"),
        corsConfig.getAllowedHeaders());
    assertEquals(Boolean.FALSE, corsConfig.getAllowCredentials());
    assertEquals(3600L, corsConfig.getMaxAge());
  }

  @Test
  void filtersBlankOriginsAndHandlesNullList() {
    CorsProperties nullProperties = new CorsProperties(null);
    assertTrue(nullProperties.allowedOrigins().isEmpty());

    CorsProperties trimmedProperties =
        new CorsProperties(java.util.Arrays.asList(" ", null, " " + LOCAL_ORIGIN + " "));
    assertEquals(List.of(LOCAL_ORIGIN), trimmedProperties.allowedOrigins());
  }

  @Test
  void allowsPreflightForConfiguredOriginAndRejectsUnknownOrigin() throws Exception {
    SecurityConfiguration configuration = new SecurityConfiguration();
    CorsConfigurationSource source =
        configuration.corsConfigurationSource(new CorsProperties(List.of(LOCAL_ORIGIN)));

    MockMvc mockMvc =
        MockMvcBuilders.standaloneSetup(new DummyAuthController())
            .addFilters(new CorsFilter(source))
            .build();

    mockMvc
        .perform(
            options(AUTH_LOGIN_PATH)
                .header(HEADER_ORIGIN, LOCAL_ORIGIN)
                .header("Access-Control-Request-Method", "POST")
                .header(
                    "Access-Control-Request-Headers",
                    "Authorization, Content-Type, Idempotency-Key"))
        .andExpect(status().isOk())
        .andExpect(header().string(HEADER_ALLOW_ORIGIN, LOCAL_ORIGIN))
        .andExpect(
            header()
                .string(
                    "Access-Control-Allow-Headers",
                    org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Authorization"),
                        org.hamcrest.Matchers.containsString("Content-Type"),
                        org.hamcrest.Matchers.containsString("Idempotency-Key"))));

    mockMvc
        .perform(
            options(AUTH_LOGIN_PATH)
                .header(HEADER_ORIGIN, "http://evil.example.com")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isForbidden())
        .andExpect(header().doesNotExist(HEADER_ALLOW_ORIGIN));
  }

  @RestController
  private static class DummyAuthController {

    @PostMapping(AUTH_LOGIN_PATH)
    void login() {
      // Stub endpoint solely for registering the route in MockMvc CORS preflight tests.
    }
  }
}
