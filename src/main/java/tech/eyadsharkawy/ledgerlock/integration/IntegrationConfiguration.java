package tech.eyadsharkawy.ledgerlock.integration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(BillersProperties.class)
class IntegrationConfiguration {}
