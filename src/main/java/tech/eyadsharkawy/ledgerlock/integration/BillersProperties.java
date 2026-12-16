package tech.eyadsharkawy.ledgerlock.integration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Externalized biller integration endpoints, timeouts, and protocol versions. */
@ConfigurationProperties(prefix = "ledgerlock.billers")
public record BillersProperties(
    @DefaultValue("10s") Duration timeout,
    @DefaultValue ElectroCo electroco,
    @DefaultValue AquaCo aquaco,
    @DefaultValue TopUpNet topupnet,
    @DefaultValue NetCo netco) {

  /** Configuration properties for the ElectroCo adapter and protocol version switch. */
  public record ElectroCo(
      @DefaultValue("http://localhost:8080/mock/electroco") String baseUrl,
      @DefaultValue("v1") String version,
      @DefaultValue("") String hmacKey) {}

  /** Configuration properties for the AquaCo SOAP adapter. */
  public record AquaCo(@DefaultValue("http://localhost:8080/mock/aquaco") String baseUrl) {}

  /** Configuration properties for the TopUpNet async adapter and callback URL. */
  public record TopUpNet(
      @DefaultValue("http://localhost:8080/mock/topupnet") String baseUrl,
      @DefaultValue("http://localhost:8080/api/v1/callbacks/topupnet") String callbackUrl) {}

  /** Configuration properties for NetCo batch file generation. */
  public record NetCo(@DefaultValue("netco-outbox") String outboxDir) {}
}
