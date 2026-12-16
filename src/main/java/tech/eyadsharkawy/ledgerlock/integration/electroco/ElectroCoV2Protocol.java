package tech.eyadsharkawy.ledgerlock.integration.electroco;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tech.eyadsharkawy.ledgerlock.integration.BillerCommunicationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerMoney;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
class ElectroCoV2Protocol implements ElectroCoProtocol {

  private static final String HEADER_TIMESTAMP = "X-Timestamp";
  private static final String HEADER_SIGNATURE = "X-Signature";

  record InquiryReq(@JsonProperty("meter_no") String meterNo) {}

  record InquiryResp(
      @JsonProperty("meter_no") String meterNo,
      @JsonProperty("customer_name") String customerName,
      @JsonProperty("amount_piasters") long amountPiasters,
      @JsonProperty("bill_id") String billId) {}

  record PayReq(
      String ref,
      @JsonProperty("meter_no") String meterNo,
      @JsonProperty("amount_piasters") long amountPiasters) {}

  record PayResp(
      String result,
      @JsonProperty("txn_id") String txnId,
      @JsonProperty("error_code") String errorCode,
      @JsonProperty("error_msg") String errorMsg) {}

  private final ObjectMapper mapper;
  private final String hmacKey;

  @Autowired
  ElectroCoV2Protocol(ObjectMapper mapper, BillersProperties props) {
    this(mapper, props.electroco().hmacKey());
  }

  ElectroCoV2Protocol(ObjectMapper mapper, String hmacKey) {
    this.mapper = mapper;
    this.hmacKey = hmacKey;
  }

  @Override
  public String version() {
    return "v2";
  }

  @Override
  public InquiryResult inquire(RestClient client, String meterNumber) {
    String body = json(new InquiryReq(meterNumber));
    String ts = timestamp();
    InquiryResp resp =
        requireBody(
            client
                .post()
                .uri("/v2/inquiry")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HEADER_TIMESTAMP, ts)
                .header(HEADER_SIGNATURE, HmacSigner.sign(hmacKey, ts + "." + body))
                .body(body)
                .retrieve()
                .body(InquiryResp.class),
            "inquiry");
    return new InquiryResult(
        ElectroCoAdapter.CODE,
        resp.billId(),
        resp.customerName(),
        BillerMoney.fromPiasters(resp.amountPiasters()),
        "EGP");
  }

  @Override
  public BillerPaymentResult pay(RestClient client, BillerPaymentRequest request) {
    String body =
        json(
            new PayReq(
                request.reference(),
                request.fields().get(ElectroCoAdapter.FIELD_METER_NUMBER),
                BillerMoney.toPiasters(request.amount())));
    String ts = timestamp();
    PayResp resp =
        requireBody(
            client
                .post()
                .uri("/v2/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HEADER_TIMESTAMP, ts)
                .header(HEADER_SIGNATURE, HmacSigner.sign(hmacKey, ts + "." + body))
                .body(body)
                .retrieve()
                .body(PayResp.class),
            "payment");
    return toResult(request.reference(), resp);
  }

  @Override
  public BillerPaymentResult query(RestClient client, String reference) {
    String path = "/v2/payments/" + reference;
    String ts = timestamp();
    PayResp resp =
        requireBody(
            client
                .get()
                .uri(path)
                .header(HEADER_TIMESTAMP, ts)
                .header(HEADER_SIGNATURE, HmacSigner.sign(hmacKey, ts + "." + path))
                .retrieve()
                .body(PayResp.class),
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
    if ("SUCCESS".equalsIgnoreCase(resp.result())) {
      return BillerPaymentResult.confirmed(reference, resp.txnId());
    }
    return BillerPaymentResult.refused(reference, resp.errorCode(), resp.errorMsg());
  }

  private String json(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (JacksonException ex) {
      throw new IllegalStateException("Failed to serialize ElectroCo v2 payload", ex);
    }
  }

  private static String timestamp() {
    return String.valueOf(Instant.now().getEpochSecond());
  }
}
