package tech.eyadsharkawy.ledgerlock.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper objectMapper;

  @Test
  void rootRedirectsToSwaggerUi() throws Exception {
    mvc.perform(get("/"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/swagger-ui/index.html"));

    mvc.perform(
            get("/")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "ledger-lock-api.eyadsharkawy.tech"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", endsWith("/swagger-ui/index.html")));
  }

  @Test
  void swaggerUiLoadsSuccessfully() throws Exception {
    mvc.perform(get("/swagger-ui/index.html"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
  }

  @Test
  void openApiSpecDocumentsEndpointsAndExcludesRootAndMockRoutes() throws Exception {
    MvcResult result =
        mvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.info.title").value("LedgerLock API"))
            .andExpect(jsonPath("$.info.version").value("1.0.0"))
            .andExpect(
                jsonPath("$.servers[*].url", hasItem("https://ledger-lock-api.eyadsharkawy.tech")))
            .andExpect(jsonPath("$.servers[*].url", hasItem("/")))
            .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
            .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
            .andExpect(jsonPath("$.security[0].bearerAuth").isArray())
            .andExpect(
                jsonPath(
                    "$.tags[*].name",
                    hasItems(
                        "Authentication",
                        "Accounts",
                        "Wallet",
                        "Biller Catalog",
                        "Biller Integration",
                        "Payments",
                        "Notifications",
                        "Reconciliation")))
            .andExpect(
                jsonPath("$.paths['/api/v1/auth/register'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/auth/register'].post.description", not(emptyOrNullString())))
            .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post.security", empty()))
            .andExpect(
                jsonPath("$.paths['/api/v1/auth/login'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/auth/login'].post.description", not(emptyOrNullString())))
            .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security", empty()))
            .andExpect(
                jsonPath("$.paths['/api/v1/accounts/me'].get.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/accounts/me'].get.description", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/admin/accounts'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/admin/accounts/{userId}/verification-upgrade'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/admin/accounts/{userId}/activate'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/admin/accounts/{userId}/deactivate'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/admin/accounts/{userId}/block'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/admin/accounts/{userId}/unblock'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/wallets/me'].get.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/wallets/me/transactions'].get.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/wallets/{userId}'].get.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/wallets/{userId}/transactions'].get.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/wallets/top-ups'].post.summary", not(emptyOrNullString())))
            .andExpect(jsonPath("$.paths['/api/v1/billers'].get.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/admin/billers'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/inquiries'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/biller-payments'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/biller-payments/{reference}'].get.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/callbacks/topupnet'].post.summary", not(emptyOrNullString())))
            .andExpect(jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.security", empty()))
            .andExpect(
                jsonPath("$.paths['/api/v1/netco/batches'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/netco/results'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/netco/items'].get.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/payments/inquiries'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/payments'].post.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/payments/{reference}'].get.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/payments/{reference}/refund-requests'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath("$.paths['/api/v1/notifications'].get.summary", not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/reconciliation/reports'].post.summary",
                    not(emptyOrNullString())))
            .andExpect(
                jsonPath(
                    "$.paths['/api/v1/reconciliation/reports'].get.summary",
                    not(emptyOrNullString())))
            .andExpect(jsonPath("$.paths['/']").doesNotExist())
            .andReturn();

    String json = result.getResponse().getContentAsString();
    assertThat(json).doesNotContain("\"/mock/");

    JsonNode root = objectMapper.readTree(json);
    JsonNode paths = root.get("paths");
    assertThat(paths).isNotNull();
    paths
        .properties()
        .forEach(
            pathEntry -> {
              String path = pathEntry.getKey();
              pathEntry
                  .getValue()
                  .properties()
                  .forEach(
                      opEntry -> {
                        String method = opEntry.getKey();
                        JsonNode op = opEntry.getValue();
                        assertThat(op.path("summary").asText())
                            .as("summary for %s %s", method, path)
                            .isNotBlank();
                        assertThat(op.path("description").asText())
                            .as("description for %s %s", method, path)
                            .isNotBlank();
                      });
            });
  }
}
