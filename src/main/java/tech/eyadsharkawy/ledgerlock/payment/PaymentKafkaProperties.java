package tech.eyadsharkawy.ledgerlock.payment;

import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized Kafka topic names and toggle for publishing payment domain events. */
@ConfigurationProperties(prefix = "ledgerlock.kafka")
public record PaymentKafkaProperties(boolean enabled, Topics topics) {

  /** Validates configured Kafka topic names. */
  public PaymentKafkaProperties {
    Objects.requireNonNull(topics, "topics must not be null");
  }

  /** Kafka topic names per payment event category. */
  public record Topics(String completed, String failed, String refunded, String refundLifecycle) {

    /** Validates non-blank topic names. */
    public Topics {
      requireText(completed, "completed");
      requireText(failed, "failed");
      requireText(refunded, "refunded");
      requireText(refundLifecycle, "refundLifecycle");
    }

    private static void requireText(String value, String name) {
      if (value == null || value.isBlank()) {
        throw new IllegalArgumentException(name + " topic must not be blank");
      }
    }
  }
}
