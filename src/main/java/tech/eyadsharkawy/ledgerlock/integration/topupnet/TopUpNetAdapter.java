package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tech.eyadsharkawy.ledgerlock.integration.BillerAdapter;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;
import tech.eyadsharkawy.ledgerlock.integration.InquiryNotSupportedException;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttp;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttpClientFactory;

@Component
class TopUpNetAdapter implements BillerAdapter {

  static final String CODE = "TOPUPNET";

  record TopUpReq(
      String reference,
      String msisdn,
      BigDecimal amount,
      @JsonProperty("callback_url") String callbackUrl) {}

  record TopUpAccepted(String status, @JsonProperty("topup_id") String topupId) {}

  record TopUpStatus(
      String status,
      @JsonProperty("topup_id") String topupId,
      @JsonProperty("error_code") String errorCode,
      String message) {}

  private final RestClient client;
  private final String callbackUrl;

  TopUpNetAdapter(BillersProperties props, BillerHttpClientFactory http) {
    this.client = http.create(props.topupnet().baseUrl());
    this.callbackUrl = props.topupnet().callbackUrl();
  }

  @Override
  public String billerCode() {
    return CODE;
  }

  @Override
  public InquiryResult inquire(InquiryRequest request) {
    throw new InquiryNotSupportedException(
        "Mobile top-up has no bill inquiry: the customer chooses the amount");
  }

  @Override
  public BillerPaymentResult pay(BillerPaymentRequest request) {
    try {
      TopUpAccepted accepted =
          BillerHttp.translate(
              CODE,
              () ->
                  client
                      .post()
                      .uri("/v1/topups")
                      .contentType(MediaType.APPLICATION_JSON)
                      .body(
                          new TopUpReq(
                              request.reference(),
                              request.fields().get("phoneNumber"),
                              request.amount(),
                              callbackUrl))
                      .retrieve()
                      .body(TopUpAccepted.class));
      return BillerPaymentResult.pending(request.reference(), accepted.topupId());
    } catch (RestClientResponseException ex) {
      return BillerHttp.paymentFromHttpError(request.reference(), ex);
    }
  }

  @Override
  public BillerPaymentResult queryPayment(String reference) {
    try {
      TopUpStatus status =
          BillerHttp.translate(
              CODE,
              () ->
                  client
                      .get()
                      .uri("/v1/topups/{ref}", reference)
                      .retrieve()
                      .body(TopUpStatus.class));
      return switch (status.status() == null ? "" : status.status().toLowerCase()) {
        case "success" -> BillerPaymentResult.confirmed(reference, status.topupId());
        case "failed" ->
            BillerPaymentResult.refused(reference, status.errorCode(), status.message());
        default -> BillerPaymentResult.pending(reference, status.topupId());
      };
    } catch (RestClientResponseException ex) {
      String code =
          ex.getStatusCode().value() == 404 ? "NOT_FOUND" : "HTTP_" + ex.getStatusCode().value();
      return BillerPaymentResult.unknown(
          reference, code, "The biller has no result for this reference");
    }
  }
}
