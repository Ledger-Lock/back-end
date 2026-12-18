package tech.eyadsharkawy.ledgerlock.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.config.annotation.RedirectViewControllerRegistration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;

class OpenApiConfigTest {

  private static final String PRODUCTION_URL = "https://ledger-lock-api.eyadsharkawy.tech";

  @Test
  void configuresOpenApiMetadataServersTagsAndBearerAuth() {
    OpenApiProperties properties =
        new OpenApiProperties(
            "LedgerLock API",
            "v1",
            "Digital wallet and utility bill-payment backend platform.",
            PRODUCTION_URL);
    OpenApiConfig config = new OpenApiConfig();

    OpenAPI openApi = config.ledgerLockOpenApi(properties);

    assertThat(openApi.getInfo().getTitle()).isEqualTo("LedgerLock API");
    assertThat(openApi.getInfo().getVersion()).isEqualTo("v1");
    assertThat(openApi.getInfo().getDescription())
        .isEqualTo("Digital wallet and utility bill-payment backend platform.");
    assertThat(openApi.getServers())
        .extracting(Server::getUrl)
        .containsExactly("/", PRODUCTION_URL);
    assertThat(openApi.getTags())
        .extracting(Tag::getName)
        .containsExactly(
            "Authentication",
            "Accounts",
            "Wallet",
            "Biller Catalog",
            "Biller Integration",
            "Payments",
            "Notifications",
            "Reconciliation",
            "Runtime Configuration",
            "Admin Dashboard");

    assertThat(openApi.getSecurity()).contains(new SecurityRequirement().addList("bearerAuth"));

    SecurityScheme bearerAuth = openApi.getComponents().getSecuritySchemes().get("bearerAuth");
    assertThat(bearerAuth).isNotNull();
    assertThat(bearerAuth.getType()).isEqualTo(SecurityScheme.Type.HTTP);
    assertThat(bearerAuth.getScheme()).isEqualTo("bearer");
    assertThat(bearerAuth.getBearerFormat()).isEqualTo("JWT");
  }

  @Test
  void omitsProductionServerWhenProductionUrlIsBlank() {
    OpenApiProperties properties =
        new OpenApiProperties("LedgerLock API", "v1", "API Description", "   ");
    OpenApiConfig config = new OpenApiConfig();

    OpenAPI openApi = config.ledgerLockOpenApi(properties);

    assertThat(openApi.getServers()).extracting(Server::getUrl).containsExactly("/");
  }

  @Test
  void registersRootRedirectToSwaggerUi() {
    ViewControllerRegistry registry = mock(ViewControllerRegistry.class);
    RedirectViewControllerRegistration registration =
        mock(RedirectViewControllerRegistration.class);
    when(registry.addRedirectViewController("/", "/swagger-ui/index.html"))
        .thenReturn(registration);

    OpenApiConfig config = new OpenApiConfig();
    config.addViewControllers(registry);

    verify(registry).addRedirectViewController("/", "/swagger-ui/index.html");
    verify(registration).setStatusCode(HttpStatus.FOUND);
  }
}
