package tech.eyadsharkawy.ledgerlock.integration;

import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class ElectroCoV1Test extends ElectroCoContractTest {

  private static final int PORT_V1 = freePort();
  private static final Path OUTBOX = tempDir();

  @DynamicPropertySource
  static void configureV1MockServer(DynamicPropertyRegistry registry) {
    registerMockServer(registry, PORT_V1, OUTBOX);
  }
}
