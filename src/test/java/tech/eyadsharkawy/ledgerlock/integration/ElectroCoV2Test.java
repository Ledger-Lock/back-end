package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tech.eyadsharkawy.ledgerlock.integration.electroco.ElectroCoV2ProtocolTestAccess;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttpClientFactory;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerMoney;
import tools.jackson.databind.ObjectMapper;

@TestPropertySource(properties = "ledgerlock.billers.electroco.version=v2")
class ElectroCoV2Test extends ElectroCoContractTest {

  private static final int PORT_V2 = freePort();
  private static final Path OUTBOX = tempDir();

  @DynamicPropertySource
  static void configureV2MockServer(DynamicPropertyRegistry registry) {
    registerMockServer(registry, PORT_V2, OUTBOX);
  }

  @Autowired private BillerHttpClientFactory http;
  @Autowired private ObjectMapper mapper;

  @Value("${ledgerlock.billers.electroco.base-url}")
  private String baseUrl;

  @Test
  void requestWithWrongSignatureIsRefusedByElectroCo() {
    RestClient client = http.create(baseUrl);
    var badClient = new ElectroCoV2ProtocolTestAccess(mapper, "wrong-test-key");
    assertThatThrownBy(() -> badClient.inquire(client, "12345678"))
        .isInstanceOfSatisfying(
            RestClientResponseException.class,
            ex -> assertThat(ex.getStatusCode().value()).isEqualTo(401));
  }

  @Test
  void piastersConversionIsExact() {
    assertThat(BillerMoney.toPiasters(new BigDecimal("352.50"))).isEqualTo(35250L);
    assertThat(BillerMoney.fromPiasters(35000L)).isEqualByComparingTo("350.00");
    BigDecimal fractionalPiaster = new BigDecimal("1.005");
    assertThatThrownBy(() -> BillerMoney.toPiasters(fractionalPiaster))
        .isInstanceOf(ArithmeticException.class);
  }
}
