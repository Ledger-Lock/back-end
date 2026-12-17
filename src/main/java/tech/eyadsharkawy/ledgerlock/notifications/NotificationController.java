package tech.eyadsharkawy.ledgerlock.notifications;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(
    name = "Notifications",
    description = "Inspect SMS and push notification delivery attempts and retry outcomes.")
class NotificationController {

  private final NotificationService notificationService;

  NotificationController(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @GetMapping
  @Operation(
      summary = "List notifications for payment reference",
      description =
          "Returns persisted SMS and push notification delivery records for a payment reference.")
  @ApiResponse(responseCode = "200", description = "Notification records retrieved")
  @ApiResponse(
      responseCode = "400",
      description = "Missing or blank paymentReference query parameter",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  List<NotificationView> listByPaymentReference(
      @Parameter(description = "LedgerLock payment reference", example = "LL-20261217-0001")
          @RequestParam
          String paymentReference) {
    return notificationService.findByPaymentReference(paymentReference);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail badRequest(IllegalArgumentException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    pd.setProperty("errorCode", "VALIDATION_ERROR");
    return pd;
  }
}
