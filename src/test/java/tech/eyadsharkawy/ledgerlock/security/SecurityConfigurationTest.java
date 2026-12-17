package tech.eyadsharkawy.ledgerlock.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class SecurityConfigurationTest {

  private final PasswordEncoder passwordEncoder = new SecurityConfiguration().passwordEncoder();

  @Test
  void encodesAndVerifiesPasswordsWithSaltedBcrypt() {
    String raw = "S3cure!Passw0rd";

    String firstHash = passwordEncoder.encode(raw);
    String secondHash = passwordEncoder.encode(raw);

    assertNotEquals(raw, firstHash);
    assertNotEquals(firstHash, secondHash);
    assertTrue(passwordEncoder.matches(raw, firstHash));
    assertTrue(passwordEncoder.matches(raw, secondHash));
    assertFalse(passwordEncoder.matches("WrongPassword", firstHash));
  }
}
