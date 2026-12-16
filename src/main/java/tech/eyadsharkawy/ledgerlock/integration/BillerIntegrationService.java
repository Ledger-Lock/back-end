package tech.eyadsharkawy.ledgerlock.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceRules;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;

/** Facade validating catalog rules and dispatching biller inquiries, payments, and re-queries. */
@Service
public class BillerIntegrationService {

  private static final Logger log = LoggerFactory.getLogger(BillerIntegrationService.class);
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";
  private static final String MDC_BILLER_CODE = "billerCode";

  private final BillerCatalogService catalog;
  private final BillerAdapterFactory factory;

  BillerIntegrationService(BillerCatalogService catalog, BillerAdapterFactory factory) {
    this.catalog = catalog;
    this.factory = factory;
  }

  /** Executes a live bill inquiry after verifying the biller, service, and input fields. */
  public InquiryResult inquire(InquiryRequest request) {
    ServiceRules rules =
        requireUsable(request.billerCode(), request.serviceCode(), request.fields());
    return withMdc(
        null, rules.billerCode(), () -> factory.forBiller(rules.billerCode()).inquire(request));
  }

  /**
   * Dispatches a bill payment, translating timeouts and transport failures into {@code UNKNOWN}.
   */
  public BillerPaymentResult pay(BillerPaymentRequest request) {
    ServiceRules rules =
        requireUsable(request.billerCode(), request.serviceCode(), request.fields());
    if (request.amount().compareTo(rules.minAmount()) < 0
        || request.amount().compareTo(rules.maxAmount()) > 0) {
      throw new BillerValidationException(
          "Amount must be between "
              + rules.minAmount()
              + " and "
              + rules.maxAmount()
              + " EGP for "
              + rules.serviceCode());
    }
    return withMdc(
        request.reference(),
        rules.billerCode(),
        () -> {
          BillerAdapter adapter = factory.forBiller(rules.billerCode());
          try {
            return adapter.pay(request);
          } catch (BillerTimeoutException ex) {
            log.warn(
                "Biller {} timed out for payment {}", rules.billerCode(), request.reference(), ex);
            return BillerPaymentResult.unknown(
                request.reference(), "TIMEOUT", "The biller did not answer in time");
          } catch (BillerCommunicationException ex) {
            log.warn(
                "Biller {} unreachable for payment {}: {}",
                rules.billerCode(),
                request.reference(),
                ex.getMessage());
            return BillerPaymentResult.unknown(
                request.reference(), "COMMUNICATION_ERROR", "The biller could not be reached");
          }
        });
  }

  /** Re-queries a biller for the status of an in-flight or {@code UNKNOWN} payment reference. */
  public BillerPaymentResult queryStatus(String billerCode, String reference) {
    return withMdc(
        reference,
        billerCode,
        () -> {
          BillerAdapter adapter = factory.forBiller(billerCode);
          try {
            return adapter.queryPayment(reference);
          } catch (BillerTimeoutException | BillerCommunicationException ex) {
            log.warn(
                "Status query failed for biller {} payment {}: {}",
                billerCode,
                reference,
                ex.getMessage());
            return BillerPaymentResult.unknown(
                reference, "QUERY_FAILED", "Could not query the biller");
          }
        });
  }

  private ServiceRules requireUsable(
      String billerCode, String serviceCode, Map<String, String> fields) {
    ServiceRules rules = catalog.rules(billerCode, serviceCode);
    List<String> errors = new ArrayList<>();
    if (!rules.billerActive()) {
      errors.add("Biller " + rules.billerCode() + " is disabled");
    }
    if (!rules.serviceActive()) {
      errors.add("Service " + rules.serviceCode() + " is disabled");
    }
    errors.addAll(rules.validateFields(fields));
    if (!errors.isEmpty()) {
      throw new BillerValidationException("Request rejected", errors);
    }
    return rules;
  }

  private static <T> T withMdc(String paymentReference, String billerCode, Supplier<T> action) {
    String previousRef = MDC.get(MDC_PAYMENT_REFERENCE);
    String previousBiller = MDC.get(MDC_BILLER_CODE);
    setOrRemove(MDC_PAYMENT_REFERENCE, paymentReference);
    setOrRemove(MDC_BILLER_CODE, billerCode);
    try {
      return action.get();
    } finally {
      setOrRemove(MDC_PAYMENT_REFERENCE, previousRef);
      setOrRemove(MDC_BILLER_CODE, previousBiller);
    }
  }

  private static void setOrRemove(String key, String value) {
    if (value == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, value);
    }
  }
}
