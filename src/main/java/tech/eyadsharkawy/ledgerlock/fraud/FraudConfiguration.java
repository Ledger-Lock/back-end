package tech.eyadsharkawy.ledgerlock.fraud;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FraudProperties.class)
class FraudConfiguration {

  @Bean
  FraudCheckChain fraudCheckChain(List<FraudRule> rules) {
    return new FraudCheckChain(rules);
  }
}
