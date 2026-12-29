package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class NetCoBatchTest {

  private static final String NETCO = "NETCO";
  private static final Path OUTBOX = tempDir();

  @DynamicPropertySource
  static void configureOutbox(DynamicPropertyRegistry registry) {
    registry.add("ledgerlock.billers.netco.outbox-dir", OUTBOX::toString);
  }

  @Autowired private BillerIntegrationService integration;
  @Autowired private NetCoBatchService batches;
  @Autowired private EventCollector events;

  private BillerPaymentRequest bill(String ref, String amount) {
    return new BillerPaymentRequest(
        ref, NETCO, "INTERNET", Map.of("accountNumber", "99887766"), new BigDecimal(amount));
  }

  @Test
  void dailyBatchFlowFromQueueToResultFile() throws IOException {
    String paid = "NC-" + UUID.randomUUID();
    String failed = "NC-" + UUID.randomUUID();

    assertThat(integration.pay(bill(paid, "150.00")).status())
        .isEqualTo(BillerPaymentStatus.PENDING);
    assertThat(integration.pay(bill(failed, "250.00")).status())
        .isEqualTo(BillerPaymentStatus.PENDING);
    integration.pay(bill(paid, "150.00"));

    var file = batches.generateBatchFile();
    assertThat(file.count()).isGreaterThanOrEqualTo(2);
    String content = Files.readString(Path.of(file.path()));
    assertThat(content)
        .startsWith("reference,account_number,amount")
        .contains(paid + ",99887766,150.00")
        .contains(failed + ",99887766,250.00");
    assertThat(content.split(paid, -1)).hasSize(2);

    var summary =
        batches.processResultFile(
            "reference,status,error_code\n"
                + paid
                + ",PAID,\n"
                + failed
                + ",FAILED,NC-BAD-ACCOUNT\nGHOST-REF,PAID,\n");
    assertThat(summary.updated()).isEqualTo(2);
    assertThat(summary.unmatched()).isEqualTo(1);

    assertThat(integration.queryStatus(NETCO, paid).status())
        .isEqualTo(BillerPaymentStatus.CONFIRMED);
    BillerPaymentResult failedResult = integration.queryStatus(NETCO, failed);
    assertThat(failedResult.status()).isEqualTo(BillerPaymentStatus.REFUSED);
    assertThat(failedResult.errorCode()).isEqualTo("NC-BAD-ACCOUNT");
    assertThat(events.forReference(paid)).hasSize(1);
    assertThat(events.forReference(failed)).hasSize(1);

    var again = batches.processResultFile(paid + ",PAID,\n");
    assertThat(again.updated()).isZero();
    assertThat(again.ignored()).isEqualTo(1);
    assertThat(events.forReference(paid)).hasSize(1);
  }

  private static Path tempDir() {
    try {
      return Files.createTempDirectory("netco-test");
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to create temp NetCo outbox directory", ex);
    }
  }
}
