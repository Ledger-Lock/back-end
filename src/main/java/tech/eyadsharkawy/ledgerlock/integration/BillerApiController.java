package tech.eyadsharkawy.ledgerlock.integration;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.BatchFileInfo;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.NetCoItemView;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.ResultSummary;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoItemStatus;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallback;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Biller Integration")
class BillerApiController {

  private final BillerIntegrationService integration;
  private final TopUpNetCallbackService callbacks;
  private final NetCoBatchService netco;

  BillerApiController(
      BillerIntegrationService integration,
      TopUpNetCallbackService callbacks,
      NetCoBatchService netco) {
    this.integration = integration;
    this.callbacks = callbacks;
    this.netco = netco;
  }

  @PostMapping("/inquiries")
  InquiryResult inquire(@Valid @RequestBody InquiryRequest request) {
    return integration.inquire(request);
  }

  @PostMapping("/biller-payments")
  BillerPaymentResult pay(@Valid @RequestBody BillerPaymentRequest request) {
    return integration.pay(request);
  }

  @GetMapping("/biller-payments/{reference}")
  BillerPaymentResult status(@PathVariable String reference, @RequestParam String billerCode) {
    return integration.queryStatus(billerCode, reference);
  }

  @PostMapping("/callbacks/topupnet")
  Map<String, String> topUpCallback(@Valid @RequestBody TopUpNetCallback callback) {
    return Map.of("outcome", callbacks.handle(callback).name());
  }

  @PostMapping("/netco/batches")
  @ResponseStatus(HttpStatus.CREATED)
  BatchFileInfo generateNetCoBatch() {
    return netco.generateBatchFile();
  }

  @PostMapping(value = "/netco/results", consumes = "text/csv")
  ResultSummary netCoResults(@RequestBody String csv) {
    return netco.processResultFile(csv);
  }

  @GetMapping("/netco/items")
  List<NetCoItemView> netCoItems(@RequestParam(required = false) NetCoItemStatus status) {
    return netco.listViews(status);
  }
}
