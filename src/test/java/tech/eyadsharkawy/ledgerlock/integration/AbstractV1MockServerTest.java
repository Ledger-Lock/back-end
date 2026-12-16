package tech.eyadsharkawy.ledgerlock.integration;

import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Shared v1 mock-server base so AquaCo and TopUpNet tests reuse one cached Spring context. */
abstract class AbstractV1MockServerTest extends AbstractMockServerTest {

  private static final int PORT_V1 = freePort();
  private static final Path OUTBOX = tempDir();

  @DynamicPropertySource
  static void configureV1MockServer(DynamicPropertyRegistry registry) {
    registerMockServer(registry, PORT_V1, OUTBOX);
  }
}
