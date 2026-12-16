package tech.eyadsharkawy.ledgerlock.integration.electroco;

import org.springframework.web.client.RestClient;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;

interface ElectroCoProtocol {

  String version();

  InquiryResult inquire(RestClient client, String meterNumber);

  BillerPaymentResult pay(RestClient client, BillerPaymentRequest request);

  BillerPaymentResult query(RestClient client, String reference);
}
