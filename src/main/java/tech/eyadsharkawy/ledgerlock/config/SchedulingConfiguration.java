package tech.eyadsharkawy.ledgerlock.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(
    name = "ledgerlock.scheduling.enabled",
    havingValue = "true",
    matchIfMissing = true)
class SchedulingConfiguration {}
