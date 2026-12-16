package tech.eyadsharkawy.ledgerlock.integration;

import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;

/** Protocol-hiding adapter contract implemented once per external biller. */
public interface BillerAdapter {

  /** Returns the unique uppercase catalog code of the biller, such as {@code ELECTROCO}. */
  String billerCode();

  /** Queries the current bill amount due from the biller. */
  InquiryResult inquire(InquiryRequest request);

  /** Dispatches a payment request to the biller. */
  BillerPaymentResult pay(BillerPaymentRequest request);

  /** Queries the current settlement status of a previously submitted payment reference. */
  BillerPaymentResult queryPayment(String reference);
}
