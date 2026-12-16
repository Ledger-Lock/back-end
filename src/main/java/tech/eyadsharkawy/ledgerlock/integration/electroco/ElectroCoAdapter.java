package tech.eyadsharkawy.ledgerlock.integration.electroco;

import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tech.eyadsharkawy.ledgerlock.integration.BillerAdapter;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttp;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttpClientFactory;

@Component
class ElectroCoAdapter implements BillerAdapter {

  static final String CODE = "ELECTROCO";
  static final String FIELD_METER_NUMBER = "meterNumber";

  private final ElectroCoProtocol protocol;
  private final RestClient client;

  ElectroCoAdapter(
      List<ElectroCoProtocol> protocols, BillersProperties props, BillerHttpClientFactory http) {
    String version = props.electroco().version();
    this.protocol =
        protocols.stream()
            .filter(candidate -> candidate.version().equalsIgnoreCase(version))
            .findFirst()
            .orElseThrow(
                () -> new IllegalStateException("Unknown ElectroCo API version: " + version));
    this.client = http.create(props.electroco().baseUrl());
  }

  @Override
  public String billerCode() {
    return CODE;
  }

  @Override
  public InquiryResult inquire(InquiryRequest request) {
    try {
      return BillerHttp.translate(
          CODE, () -> protocol.inquire(client, request.fields().get(FIELD_METER_NUMBER)));
    } catch (RestClientResponseException ex) {
      throw BillerHttp.inquiryFromHttpError(CODE, ex);
    }
  }

  @Override
  public BillerPaymentResult pay(BillerPaymentRequest request) {
    try {
      return BillerHttp.translate(CODE, () -> protocol.pay(client, request));
    } catch (RestClientResponseException ex) {
      return BillerHttp.paymentFromHttpError(request.reference(), ex);
    }
  }

  @Override
  public BillerPaymentResult queryPayment(String reference) {
    try {
      return BillerHttp.translate(CODE, () -> protocol.query(client, reference));
    } catch (RestClientResponseException ex) {
      String code =
          ex.getStatusCode().value() == 404 ? "NOT_FOUND" : "HTTP_" + ex.getStatusCode().value();
      return BillerPaymentResult.unknown(
          reference, code, "The biller has no confirmed payment for this reference");
    }
  }
}
