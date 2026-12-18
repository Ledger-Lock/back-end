package tech.eyadsharkawy.ledgerlock.fees;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.FeeConfigView;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.PromotionView;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.UpdateFeeConfigRequest;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.UpsertPromotionRequest;

@RestController
@RequestMapping("/api/v1/admin/config")
@Tag(
    name = "Runtime Configuration",
    description = "Manage runtime fee rules, promotion windows, and fraud limits (ADMIN only).")
class AdminFeeConfigController {

  private static final String MEDIA_JSON = "application/json";
  private static final String DESC_UNAUTHORIZED = "Authentication required";
  private static final String DESC_FORBIDDEN = "ADMIN role required";
  private static final String DESC_BAD_REQUEST = "Invalid configuration values or blank reason";

  private final RuntimeFeeConfigService service;

  AdminFeeConfigController(RuntimeFeeConfigService service) {
    this.service = service;
  }

  @GetMapping("/fees")
  @Operation(
      summary = "Get active fee rules",
      description = "Returns the current runtime fee rules and agent commission rate.")
  @ApiResponse(responseCode = "200", description = "Active fee rules returned")
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  FeeConfigView getFeeConfig() {
    return service.getFeeConfig();
  }

  @PutMapping("/fees")
  @Operation(
      summary = "Update fee rules at runtime",
      description =
          "Persists updated fee tiers and agent commission rate, taking effect immediately on"
              + " subsequent inquiries and payments, and records an audit log entry.")
  @ApiResponse(responseCode = "200", description = "Fee rules updated")
  @ApiResponse(
      responseCode = "400",
      description = DESC_BAD_REQUEST,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  FeeConfigView updateFeeConfig(@Valid @RequestBody UpdateFeeConfigRequest request) {
    return service.updateFeeConfig(request);
  }

  @GetMapping("/promotions")
  @Operation(
      summary = "List configured and database promotions",
      description = "Lists all promotion windows from static configuration and database overrides.")
  @ApiResponse(responseCode = "200", description = "Promotions returned")
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  List<PromotionView> listPromotions() {
    return service.listPromotions();
  }

  @PostMapping("/promotions")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Create promotion window",
      description =
          "Creates a biller promotion window effective immediately without restart and records an"
              + " audit log entry.")
  @ApiResponse(responseCode = "201", description = "Promotion created")
  @ApiResponse(
      responseCode = "400",
      description = DESC_BAD_REQUEST,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  PromotionView createPromotion(@Valid @RequestBody UpsertPromotionRequest request) {
    return service.createPromotion(request);
  }

  @PutMapping("/promotions/{promotionId}")
  @Operation(
      summary = "Update promotion window",
      description = "Updates an existing database promotion window and records an audit log entry.")
  @ApiResponse(responseCode = "200", description = "Promotion updated")
  @ApiResponse(
      responseCode = "400",
      description = DESC_BAD_REQUEST,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "404",
      description = "Promotion not found",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  PromotionView updatePromotion(
      @Parameter(description = "Promotion UUID") @PathVariable UUID promotionId,
      @Valid @RequestBody UpsertPromotionRequest request) {
    return service.updatePromotion(promotionId, request);
  }

  @DeleteMapping("/promotions/{promotionId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Delete promotion window",
      description = "Deletes a database promotion window and records an audit log entry.")
  @ApiResponse(responseCode = "204", description = "Promotion deleted")
  @ApiResponse(
      responseCode = "400",
      description = DESC_BAD_REQUEST,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "404",
      description = "Promotion not found",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  void deletePromotion(
      @Parameter(description = "Promotion UUID") @PathVariable UUID promotionId,
      @Parameter(description = "Non-blank audit reason") @RequestParam @NotBlank String reason) {
    service.deletePromotion(promotionId, reason);
  }
}
