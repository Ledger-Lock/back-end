package tech.eyadsharkawy.ledgerlock.payment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.FieldDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceRules;
import tech.eyadsharkawy.ledgerlock.fees.FeeBreakdown;
import tech.eyadsharkawy.ledgerlock.fees.FeeCalculator;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejection;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerIntegrationService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ExecutePaymentRequest;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentInquiryResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

/**
 * Orchestrates bill inquiries and end-to-end bill payments without holding database locks across
 * external biller I/O.
 */
@Service
public class PaymentOrchestrationService {

  private final BillerCatalogService billerCatalogService;
  private final BillerIntegrationService billerIntegrationService;
  private final FeeCalculator feeCalculator;
  private final PaymentExecutionService paymentExecutionService;
  private final PaymentLifecycleService paymentLifecycleService;
  private final PaymentQueryService paymentQueryService;
  private final SecurityActorProvider actorProvider;

  PaymentOrchestrationService(
      BillerCatalogService billerCatalogService,
      BillerIntegrationService billerIntegrationService,
      FeeCalculator feeCalculator,
      PaymentExecutionService paymentExecutionService,
      PaymentLifecycleService paymentLifecycleService,
      PaymentQueryService paymentQueryService,
      SecurityActorProvider actorProvider) {
    this.billerCatalogService = billerCatalogService;
    this.billerIntegrationService = billerIntegrationService;
    this.feeCalculator = feeCalculator;
    this.paymentExecutionService = paymentExecutionService;
    this.paymentLifecycleService = paymentLifecycleService;
    this.paymentQueryService = paymentQueryService;
    this.actorProvider = actorProvider;
  }

  /** Runs a live bill inquiry and calculates the applicable fee and total payable amount. */
  public PaymentInquiryResponse inquire(InquiryRequest request, boolean agentInitiated) {
    Objects.requireNonNull(request, "request must not be null");
    InquiryResult result = billerIntegrationService.inquire(request);
    ServiceCategory category = parseServiceCategory(request.serviceCode());
    FeeBreakdown breakdown =
        feeCalculator.calculate(result.billerCode(), category, result.amountDue(), agentInitiated);
    return new PaymentInquiryResponse(
        result.billerCode(),
        request.serviceCode().trim().toUpperCase(Locale.ROOT),
        result.billReference(),
        result.customerName(),
        breakdown.billAmount(),
        breakdown.serviceFee(),
        breakdown.totalAmount(),
        result.currency());
  }

  /**
   * Executes an idempotent payment across separate transactions: (1) fraud checks + hold +
   * SENT_TO_BILLER, (2) external biller call with no open DB transaction, and (3) settlement,
   * failure release, or UNKNOWN marking.
   */
  public PaymentView executePayment(ExecutePaymentRequest request, String headerIdempotencyKey) {
    Objects.requireNonNull(request, "request must not be null");
    UUID actorId = actorProvider.requireActorId();
    String idempotencyKey = resolveIdempotencyKey(request.idempotencyKey(), headerIdempotencyKey);
    String paymentReference = resolvePaymentReference(request.paymentReference());

    ServiceRules rules =
        billerCatalogService.rules(request.billerCode(), request.serviceCategory().name());
    if (!rules.billerActive() || !rules.serviceActive()) {
      throw new BillerValidationException(
          "Biller or service is inactive: " + rules.billerCode() + "/" + rules.serviceCode());
    }
    Map<String, String> resolvedFields =
        resolveFields(rules, request.fields(), request.customerIdentifier());
    List<String> fieldErrors = rules.validateFields(resolvedFields);
    if (!fieldErrors.isEmpty()) {
      throw new BillerValidationException("Payment fields rejected", fieldErrors);
    }
    String customerIdentifier =
        resolveCustomerIdentifier(rules, resolvedFields, request.customerIdentifier());

    PaymentRequest paymentRequest =
        new PaymentRequest(
            paymentReference,
            idempotencyKey,
            request.payerUserId(),
            actorId,
            rules.billerCode(),
            request.serviceCategory(),
            request.billAmount(),
            customerIdentifier);

    PaymentExecutionResult started =
        paymentExecutionService.startAndMarkSentToBiller(paymentRequest);
    Payment payment = started.payment();
    if (started.duplicate() || payment.status() == PaymentStatus.REJECTED) {
      FraudRejection rejection = started.rejection().orElse(null);
      return paymentQueryService
          .getPaymentView(payment.paymentReference())
          .withOutcome(
              started.duplicate(),
              rejection == null ? null : rejection.code().name(),
              rejection == null ? null : rejection.message());
    }

    BillerPaymentResult billerResult =
        billerIntegrationService.pay(
            new BillerPaymentRequest(
                payment.paymentReference(),
                rules.billerCode(),
                rules.serviceCode(),
                resolvedFields,
                payment.billAmount()));

    return applyBillerOutcome(payment.id(), payment.paymentReference(), billerResult);
  }

  private PaymentView applyBillerOutcome(
      UUID paymentId, String paymentReference, BillerPaymentResult result) {
    return switch (result.status()) {
      case CONFIRMED ->
          paymentExecutionService.completeAndBuildView(
              paymentId, "Biller confirmed payment", result.billerReference());
      case REFUSED -> {
        paymentExecutionService.fail(paymentId, formatReason(result, "Biller refused"));
        yield paymentQueryService.getPaymentView(paymentReference);
      }
      case PENDING -> {
        recordBillerReferenceIfPresent(paymentId, result);
        yield paymentQueryService.getPaymentView(paymentReference);
      }
      case UNKNOWN -> {
        paymentExecutionService.markUnknown(paymentId, formatReason(result, "Biller timeout"));
        yield paymentQueryService.getPaymentView(paymentReference);
      }
      default -> throw new IllegalStateException("Unexpected biller status: " + result.status());
    };
  }

  private void recordBillerReferenceIfPresent(UUID paymentId, BillerPaymentResult result) {
    if (hasText(result.billerReference())) {
      paymentLifecycleService.recordBillerTransactionId(paymentId, result.billerReference());
    }
  }

  private static String resolveIdempotencyKey(String bodyKey, String headerKey) {
    if (hasText(headerKey)) {
      return headerKey.trim();
    }
    if (hasText(bodyKey)) {
      return bodyKey.trim();
    }
    throw new IllegalArgumentException(
        "Idempotency-Key header or request.idempotencyKey must be provided");
  }

  private static String resolvePaymentReference(String bodyReference) {
    if (hasText(bodyReference)) {
      return bodyReference.trim();
    }
    return "LL-" + UUID.randomUUID();
  }

  private static Map<String, String> resolveFields(
      ServiceRules rules, Map<String, String> suppliedFields, String customerIdentifier) {
    Map<String, String> fields =
        suppliedFields == null ? new LinkedHashMap<>() : new LinkedHashMap<>(suppliedFields);
    if (fields.isEmpty() && hasText(customerIdentifier) && !rules.fields().isEmpty()) {
      FieldDto primary =
          rules.fields().stream()
              .filter(FieldDto::required)
              .findFirst()
              .orElse(rules.fields().getFirst());
      fields.put(primary.name(), customerIdentifier.trim());
    }
    return Map.copyOf(fields);
  }

  private static String resolveCustomerIdentifier(
      ServiceRules rules, Map<String, String> resolvedFields, String customerIdentifier) {
    if (hasText(customerIdentifier)) {
      return customerIdentifier.trim();
    }
    for (FieldDto field : rules.fields()) {
      String value = resolvedFields.get(field.name());
      if (hasText(value)) {
        return value.trim();
      }
    }
    return resolvedFields.values().stream()
        .filter(PaymentOrchestrationService::hasText)
        .findFirst()
        .map(String::trim)
        .orElseThrow(
            () -> new IllegalArgumentException("customerIdentifier or fields must be provided"));
  }

  private static ServiceCategory parseServiceCategory(String serviceCode) {
    try {
      return ServiceCategory.valueOf(serviceCode.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException _) {
      throw new BillerValidationException("Unsupported service category: " + serviceCode);
    }
  }

  private static String formatReason(BillerPaymentResult result, String fallback) {
    String code = result.errorCode();
    String msg = result.message();
    if (hasText(code) && hasText(msg)) {
      return code + ": " + msg;
    }
    if (hasText(msg)) {
      return msg;
    }
    if (hasText(code)) {
      return code;
    }
    return fallback;
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
