package tech.eyadsharkawy.ledgerlock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class LedgerLockApplicationTests {

  @Test
  void contextLoads() {}
}
