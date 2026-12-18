package tech.eyadsharkawy.ledgerlock.fraud;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.fraud.FraudConfigDtos.FraudLimitsView;
import tech.eyadsharkawy.ledgerlock.fraud.FraudConfigDtos.UpdateFraudLimitsRequest;

@RestController
@RequestMapping("/api/v1/admin/config")
@Tag(
    name = "Runtime Configuration",
    description = "Manage runtime fee rules, promotion windows, and fraud limits (ADMIN only).")
class AdminFraudConfigController {

  private static final String MEDIA_JSON = "application/json";

  private final RuntimeFraudConfigService service;

  AdminFraudConfigController(RuntimeFraudConfigService service) {
    this.service = service;
  }

  @GetMapping("/fraud-limits")
  @Operation(
      summary = "Get active fraud limits",
      description = "Returns the current runtime single-payment, daily, and velocity limits.")
  @ApiResponse(responseCode = "200", description = "Active fraud limits returned")
  @ApiResponse(
      responseCode = "401",
      description = "Authentication required",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = "ADMIN role required",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  FraudLimitsView getFraudLimits() {
    return service.getFraudLimits();
  }

  @PutMapping("/fraud-limits")
  @Operation(
      summary = "Update fraud limits at runtime",
      description =
          "Persists updated single-payment, daily, and velocity limits, taking effect immediately"
              + " on subsequent fraud checks, and records an audit log entry.")
  @ApiResponse(responseCode = "200", description = "Fraud limits updated")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid fraud limits or blank reason",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "401",
      description = "Authentication required",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = "ADMIN role required",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  FraudLimitsView updateFraudLimits(@Valid @RequestBody UpdateFraudLimitsRequest request) {
    return service.updateFraudLimits(request);
  }
}
