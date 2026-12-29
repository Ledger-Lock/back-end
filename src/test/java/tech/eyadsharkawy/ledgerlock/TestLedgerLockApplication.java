package tech.eyadsharkawy.ledgerlock;

import org.springframework.boot.SpringApplication;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

public class TestLedgerLockApplication {

  public static void main(String[] args) {
    SpringApplication.from(LedgerLockApplication::main)
        .with(TestcontainersConfiguration.class)
        .run(args);
  }
}
