package tech.eyadsharkawy.ledgerlock.integration.aquaco;

import static tech.eyadsharkawy.ledgerlock.integration.aquaco.SoapXml.el;
import static tech.eyadsharkawy.ledgerlock.integration.aquaco.SoapXml.envelope;

import java.math.BigDecimal;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.w3c.dom.Document;
import tech.eyadsharkawy.ledgerlock.integration.BillerAdapter;
import tech.eyadsharkawy.ledgerlock.integration.BillerCommunicationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerRejectedException;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttp;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerHttpClientFactory;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerMoney;

@Component
class AquaCoAdapter implements BillerAdapter {

  private static final String CODE = "AQUACO";
  private static final String TAG_FAULT = "Fault";
  private static final String TAG_RESULT_CODE = "ResultCode";
  private static final String TAG_AQUA_TXN_ID = "AquaTxnId";
  private static final String TAG_FAULT_CODE = "faultcode";

  private final RestClient client;

  AquaCoAdapter(BillersProperties props, BillerHttpClientFactory http) {
    this.client = http.create(props.aquaco().baseUrl());
  }

  @Override
  public String billerCode() {
    return CODE;
  }

  @Override
  public InquiryResult inquire(InquiryRequest request) {
    Document doc =
        send(
            envelope(
                "<aq:BillInquiryRequest>"
                    + el("CustNo", request.fields().get("customerNumber"))
                    + "</aq:BillInquiryRequest>"));
    failOnFault(doc);
    return new InquiryResult(
        CODE,
        SoapXml.text(doc, "BillNo"),
        SoapXml.text(doc, "CustName"),
        new BigDecimal(SoapXml.text(doc, "AmountDue")),
        "EGP");
  }

  @Override
  public BillerPaymentResult pay(BillerPaymentRequest request) {
    Document doc =
        send(
            envelope(
                "<aq:PaymentRequest>"
                    + el("TxnRef", request.reference())
                    + el("CustNo", request.fields().get("customerNumber"))
                    + el("Amount", BillerMoney.plain(request.amount()))
                    + "</aq:PaymentRequest>"));
    if (SoapXml.has(doc, TAG_FAULT)) {
      String code = SoapXml.text(doc, TAG_FAULT_CODE);
      String message = AquaCoErrors.friendly(code, SoapXml.text(doc, "faultstring"));
      return AquaCoErrors.isServerSide(code)
          ? BillerPaymentResult.unknown(request.reference(), code, message)
          : BillerPaymentResult.refused(request.reference(), code, message);
    }
    if ("00".equals(SoapXml.text(doc, TAG_RESULT_CODE))) {
      return BillerPaymentResult.confirmed(request.reference(), SoapXml.text(doc, TAG_AQUA_TXN_ID));
    }
    return BillerPaymentResult.refused(
        request.reference(),
        SoapXml.text(doc, TAG_RESULT_CODE),
        "The water company refused the payment");
  }

  @Override
  public BillerPaymentResult queryPayment(String reference) {
    Document doc =
        send(
            envelope(
                "<aq:PaymentStatusRequest>"
                    + el("TxnRef", reference)
                    + "</aq:PaymentStatusRequest>"));
    if (SoapXml.has(doc, TAG_FAULT)) {
      return BillerPaymentResult.unknown(
          reference, SoapXml.text(doc, TAG_FAULT_CODE), "Could not read the payment status");
    }
    String code = SoapXml.text(doc, TAG_RESULT_CODE);
    return switch (code == null ? "" : code) {
      case "00" -> BillerPaymentResult.confirmed(reference, SoapXml.text(doc, TAG_AQUA_TXN_ID));
      case "01" ->
          BillerPaymentResult.refused(
              reference, "AQ-FAILED", "The water company reports the payment as failed");
      default ->
          BillerPaymentResult.unknown(
              reference, "NOT_FOUND", "The biller has no payment for this reference");
    };
  }

  private void failOnFault(Document doc) {
    if (SoapXml.has(doc, TAG_FAULT)) {
      String code = SoapXml.text(doc, TAG_FAULT_CODE);
      String message = AquaCoErrors.friendly(code, SoapXml.text(doc, "faultstring"));
      if (AquaCoErrors.isServerSide(code)) {
        throw new BillerCommunicationException(message);
      }
      throw new BillerRejectedException(code, message);
    }
  }

  private Document send(String xml) {
    String body;
    try {
      body =
          BillerHttp.translate(
              CODE,
              () ->
                  client
                      .post()
                      .uri("/soap")
                      .contentType(MediaType.TEXT_XML)
                      .header("SOAPAction", "urn:aquaco")
                      .body(xml)
                      .retrieve()
                      .body(String.class));
    } catch (RestClientResponseException ex) {
      body = ex.getResponseBodyAsString();
    }
    try {
      return SoapXml.parse(body);
    } catch (IllegalArgumentException ex) {
      throw new BillerCommunicationException("AquaCo sent an unreadable answer", ex);
    }
  }
}
