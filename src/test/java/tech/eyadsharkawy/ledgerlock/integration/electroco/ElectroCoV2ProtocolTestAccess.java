package tech.eyadsharkawy.ledgerlock.integration.electroco;

import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

/** Test-only bridge into package-private {@link ElectroCoV2Protocol} to verify wrong-key calls. */
public class ElectroCoV2ProtocolTestAccess {

  private final ElectroCoV2Protocol protocol;

  public ElectroCoV2ProtocolTestAccess(ObjectMapper mapper, String hmacKey) {
    this.protocol = new ElectroCoV2Protocol(mapper, hmacKey);
  }

  public Object inquire(RestClient client, String meter) {
    return protocol.inquire(client, meter);
  }
}
