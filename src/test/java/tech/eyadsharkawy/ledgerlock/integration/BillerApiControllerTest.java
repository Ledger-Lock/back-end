package tech.eyadsharkawy.ledgerlock.integration;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService;

class BillerApiControllerTest {

  private final MockMvc mvc =
      MockMvcBuilders.standaloneSetup(
              new BillerApiController(
                  mock(BillerIntegrationService.class),
                  mock(TopUpNetCallbackService.class),
                  mock(NetCoBatchService.class)))
          .build();

  @Test
  void directBillerPaymentEndpointIsNotAvailable() throws Exception {
    mvc.perform(post("/api/v1/biller-payments").contentType("application/json").content("{}"))
        .andExpect(status().isNotFound());
  }
}
