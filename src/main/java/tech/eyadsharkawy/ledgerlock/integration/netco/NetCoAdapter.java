package tech.eyadsharkawy.ledgerlock.integration.netco;

import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.integration.BillerAdapter;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.InquiryNotSupportedException;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.NetCoItemView;

@Component
class NetCoAdapter implements BillerAdapter {

  static final String CODE = "NETCO";

  private final NetCoBatchService batches;

  NetCoAdapter(NetCoBatchService batches) {
    this.batches = batches;
  }

  @Override
  public String billerCode() {
    return CODE;
  }

  @Override
  public InquiryResult inquire(InquiryRequest request) {
    throw new InquiryNotSupportedException(
        "NetCo has no live inquiry: enter the amount from the customer's bill");
  }

  @Override
  public BillerPaymentResult pay(BillerPaymentRequest request) {
    NetCoItemView item =
        batches.queue(request.reference(), request.fields().get("accountNumber"), request.amount());
    return toResult(request.reference(), item);
  }

  @Override
  public BillerPaymentResult queryPayment(String reference) {
    NetCoItemView item = batches.find(reference);
    if (item == null) {
      return BillerPaymentResult.unknown(
          reference, "NOT_FOUND", "No NetCo payment with this reference");
    }
    return toResult(reference, item);
  }

  private static BillerPaymentResult toResult(String reference, NetCoItemView item) {
    return switch (item.status()) {
      case QUEUED, SENT -> BillerPaymentResult.pending(reference, item.batchFile());
      case PAID -> BillerPaymentResult.confirmed(reference, item.batchFile());
      case FAILED ->
          BillerPaymentResult.refused(reference, item.errorCode(), "NetCo refused the payment");
    };
  }
}
