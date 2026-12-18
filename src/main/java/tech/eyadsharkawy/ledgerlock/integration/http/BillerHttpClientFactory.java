package tech.eyadsharkawy.ledgerlock.integration.http;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;

/** Factory creating isolated {@link RestClient} instances per biller with configured timeouts. */
@Component
public class BillerHttpClientFactory {

  private final Duration timeout;

  /** Initializes the factory with the global biller timeout configuration. */
  public BillerHttpClientFactory(BillersProperties props) {
    this.timeout = props.timeout();
  }

  /** Builds a {@link RestClient} bound to {@code baseUrl} with isolated connect/read timeouts. */
  public RestClient create(String baseUrl) {
    HttpClient http =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(timeout)
            .build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(timeout);
    return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
  }
}
