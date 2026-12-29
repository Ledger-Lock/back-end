package tech.eyadsharkawy.ledgerlock.integration;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

/** Base integration test starting the full app and built-in mock billers on a dynamic port. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties = {
      "ledgerlock.billers.timeout=1s",
      "ledgerlock.mock.enabled=true",
      "ledgerlock.billers.electroco.hmac-key=test-electroco-key"
    })
public abstract class AbstractMockServerTest {

  private static final AtomicInteger NEXT_PORT = new AtomicInteger(20000);

  @Autowired protected MockBillerControl control;
  @Autowired protected BillerIntegrationService integration;
  @Autowired protected EventCollector events;

  @AfterEach
  void resetMocks() {
    control.reset();
  }

  protected static void registerMockServer(
      DynamicPropertyRegistry registry, int port, Path outbox) {
    String base = "http://localhost:" + port;
    registry.add("server.port", () -> port);
    registry.add("ledgerlock.billers.electroco.base-url", () -> base + "/mock/electroco");
    registry.add("ledgerlock.billers.aquaco.base-url", () -> base + "/mock/aquaco");
    registry.add("ledgerlock.billers.topupnet.base-url", () -> base + "/mock/topupnet");
    registry.add(
        "ledgerlock.billers.topupnet.callback-url", () -> base + "/api/v1/callbacks/topupnet");
    registry.add("ledgerlock.billers.netco.outbox-dir", outbox::toString);
  }

  protected static String newReference() {
    return "REF-" + UUID.randomUUID();
  }

  protected static int freePort() {
    for (int attempt = 0; attempt < 1000; attempt++) {
      int candidate = NEXT_PORT.getAndIncrement();
      try (ServerSocket socket = new ServerSocket(candidate)) {
        return socket.getLocalPort();
      } catch (IOException _) {
        // Port already in use; try the next candidate outside OS ephemeral ranges.
      }
    }
    throw new IllegalStateException("Failed to allocate free test port after 1000 attempts");
  }

  protected static Path tempDir() {
    try {
      return Files.createTempDirectory("netco-outbox");
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to create temp outbox directory", ex);
    }
  }
}
