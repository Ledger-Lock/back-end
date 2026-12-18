package tech.eyadsharkawy.ledgerlock.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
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

  @Test
  void rejectsBlankOrShortJwtSecretAndNonPositiveTtl() {
    Duration oneHour = Duration.ofHours(1);
    Duration zero = Duration.ZERO;
    String validSecret = "a-valid-32-byte-jwt-secret-key!!";

    assertThrows(IllegalArgumentException.class, () -> new JwtProperties("  ", oneHour));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties("too-short", oneHour));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties(validSecret, zero));
    Duration negative = Duration.ofSeconds(-1);
    String validSecret = "a-valid-32-byte-jwt-secret-key!!";

    assertThrows(IllegalArgumentException.class, () -> new JwtProperties(null, oneHour));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties("  ", oneHour));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties("too-short", oneHour));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties(validSecret, null));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties(validSecret, zero));
    assertThrows(IllegalArgumentException.class, () -> new JwtProperties(validSecret, negative));
  }
}
