package tech.eyadsharkawy.ledgerlock.integration.electroco;

import java.math.BigDecimal;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tech.eyadsharkawy.ledgerlock.integration.BillerCommunicationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;

@Component
class ElectroCoV1Protocol implements ElectroCoProtocol {

  record InquiryReq(String meterNumber) {}

  record InquiryResp(
      String meterNumber, String customerName, BigDecimal amountDue, String billId) {}

  record PayReq(String reference, String meterNumber, BigDecimal amount) {}

  record PayResp(String status, String transactionId, String errorCode, String message) {}

  @Override
  public String version() {
    return "v1";
  }

  @Override
  public InquiryResult inquire(RestClient client, String meterNumber) {
    InquiryResp resp =
        requireBody(
            client
                .post()
                .uri("/v1/inquiry")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new InquiryReq(meterNumber))
                .retrieve()
                .body(InquiryResp.class),
            "inquiry");
    return new InquiryResult(
        ElectroCoAdapter.CODE, resp.billId(), resp.customerName(), resp.amountDue(), "EGP");
  }

  @Override
  public BillerPaymentResult pay(RestClient client, BillerPaymentRequest request) {
    PayResp resp =
        requireBody(
            client
                .post()
                .uri("/v1/payment")
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    new PayReq(
                        request.reference(),
                        request.fields().get(ElectroCoAdapter.FIELD_METER_NUMBER),
                        request.amount()))
                .retrieve()
                .body(PayResp.class),
            "payment");
    return toResult(request.reference(), resp);
  }

  @Override
  public BillerPaymentResult query(RestClient client, String reference) {
    PayResp resp =
        requireBody(
            client.get().uri("/v1/payment/{ref}", reference).retrieve().body(PayResp.class),
            "status query");
    return toResult(reference, resp);
  }

  private static <T> T requireBody(T body, String operation) {
    if (body == null) {
      throw new BillerCommunicationException(
          "ElectroCo returned an empty " + operation + " response");
    }
    return body;
  }

  private static BillerPaymentResult toResult(String reference, PayResp resp) {
    if ("PAID".equalsIgnoreCase(resp.status())) {
      return BillerPaymentResult.confirmed(reference, resp.transactionId());
    }
    return BillerPaymentResult.refused(reference, resp.errorCode(), resp.message());
  }
}
