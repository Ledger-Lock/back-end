package tech.eyadsharkawy.ledgerlock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

  @Autowired private MockMvc mvc;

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
            .andExpect(jsonPath("$.info.version").value("v1"))
            .andExpect(
                jsonPath("$.servers[*].url", hasItem("https://ledger-lock-api.eyadsharkawy.tech")))
            .andExpect(jsonPath("$.servers[*].url", hasItem("/")))
            .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
            .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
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
  }
}
