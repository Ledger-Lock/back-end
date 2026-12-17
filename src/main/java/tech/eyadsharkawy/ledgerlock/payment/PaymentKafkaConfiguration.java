package tech.eyadsharkawy.ledgerlock.payment;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@EnableConfigurationProperties(PaymentKafkaProperties.class)
@ConditionalOnProperty(
    name = "ledgerlock.kafka.enabled",
    havingValue = "true",
    matchIfMissing = true)
class PaymentKafkaConfiguration {

  @Bean
  NewTopic paymentCompletedTopic(PaymentKafkaProperties properties) {
    return TopicBuilder.name(properties.topics().completed()).partitions(3).replicas(1).build();
  }

  @Bean
  NewTopic paymentFailedTopic(PaymentKafkaProperties properties) {
    return TopicBuilder.name(properties.topics().failed()).partitions(3).replicas(1).build();
  }

  @Bean
  NewTopic paymentRefundedTopic(PaymentKafkaProperties properties) {
    return TopicBuilder.name(properties.topics().refunded()).partitions(3).replicas(1).build();
  }

  @Bean
  NewTopic paymentRefundLifecycleTopic(PaymentKafkaProperties properties) {
    return TopicBuilder.name(properties.topics().refundLifecycle())
        .partitions(3)
        .replicas(1)
        .build();
  }
}
