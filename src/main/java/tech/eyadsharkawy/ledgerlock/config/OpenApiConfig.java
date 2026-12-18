package tech.eyadsharkawy.ledgerlock.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(OpenApiProperties.class)
class OpenApiConfig implements WebMvcConfigurer {

  private static final String BEARER_SCHEME_NAME = "bearerAuth";

  @Override
  public void addViewControllers(ViewControllerRegistry registry) {
    registry
        .addRedirectViewController("/", "/swagger-ui/index.html")
        .setStatusCode(HttpStatus.FOUND);
  }

  @Bean
  OpenAPI ledgerLockOpenApi(OpenApiProperties properties) {
    List<Server> servers = new ArrayList<>();
    servers.add(new Server().url("/").description("Current server"));
    if (properties.productionServerUrl() != null && !properties.productionServerUrl().isBlank()) {
      servers.add(new Server().url(properties.productionServerUrl()).description("Production API"));
    }

    return new OpenAPI()
        .info(
            new Info()
                .title(properties.title())
                .version(properties.version())
                .description(properties.description()))
        .servers(servers)
        .tags(
            List.of(
                new Tag()
                    .name("Authentication")
                    .description(
                        "Register new customer accounts and obtain stateless JWT bearer tokens."),
                new Tag()
                    .name("Accounts")
                    .description(
                        "Inspect authenticated account details and perform support/admin account"
                            + " lifecycle actions."),
                new Tag()
                    .name("Wallet")
                    .description(
                        "Query wallet balances, inspect immutable ledger history, and execute"
                            + " idempotent top-ups."),
                new Tag()
                    .name("Biller Catalog")
                    .description(
                        "Browse active billers/services and manage biller catalog definitions."),
                new Tag()
                    .name("Biller Integration")
                    .description(
                        "Execute bill inquiries, submit biller payments, receive async callbacks,"
                            + " and manage NetCo CSV batches."),
                new Tag()
                    .name("Payments")
                    .description(
                        "Bill inquiry with fee calculation, idempotent bill payments, support"
                            + " lookup, and refund workflows."),
                new Tag()
                    .name("Notifications")
                    .description(
                        "Inspect SMS and push notification delivery attempts and retry outcomes."),
                new Tag()
                    .name("Reconciliation")
                    .description(
                        "Upload nightly biller settlement CSVs and inspect discrepancy reports."),
                new Tag()
                    .name("Runtime Configuration")
                    .description(
                        "Manage runtime fee rules, promotion windows, and fraud limits (ADMIN"
                            + " only)."),
                new Tag()
                    .name("Admin Dashboard")
                    .description(
                        "Daily financial totals, fees, commissions, and failures per biller"
                            + " (ADMIN only).")))
        .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME_NAME))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER_SCHEME_NAME,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Stateless JWT bearer token issued by LedgerLock auth.")));
  }
}
