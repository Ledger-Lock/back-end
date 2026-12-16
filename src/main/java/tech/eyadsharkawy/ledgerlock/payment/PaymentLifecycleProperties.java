package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized configuration properties for payment lifecycle timeouts and UNKNOWN retries. */
@ConfigurationProperties(prefix = "ledgerlock.payment")
public record PaymentLifecycleProperties(
    Duration billerTimeout, int unknownMaxRetries, List<Duration> unknownRetryDelays) {

  /** Validates configured payment timeout and retry schedule invariants. */
  public PaymentLifecycleProperties {
    Objects.requireNonNull(billerTimeout, "billerTimeout must not be null");
    if (billerTimeout.isNegative() || billerTimeout.isZero()) {
      throw new IllegalArgumentException("billerTimeout must be positive");
    }
    if (unknownMaxRetries < 0) {
      throw new IllegalArgumentException("unknownMaxRetries must not be negative");
    }
    unknownRetryDelays = unknownRetryDelays == null ? List.of() : List.copyOf(unknownRetryDelays);
    if (unknownRetryDelays.size() < unknownMaxRetries) {
      throw new IllegalArgumentException(
          "unknownRetryDelays must contain at least unknownMaxRetries entries");
    }
    for (Duration delay : unknownRetryDelays) {
      Objects.requireNonNull(delay, "unknownRetryDelays must not contain null entries");
      if (delay.isNegative() || delay.isZero()) {
        throw new IllegalArgumentException("unknownRetryDelays entries must be positive");
      }
    }
  }

  /** Returns the configured retry delay for the zero-based {@code attemptIndex}. */
  public Duration retryDelayForAttempt(int attemptIndex) {
    if (attemptIndex < 0 || attemptIndex >= unknownMaxRetries) {
      throw new IllegalArgumentException(
          "attemptIndex must be between 0 and " + (unknownMaxRetries - 1));
    }
    return unknownRetryDelays.get(attemptIndex);
  }
}
