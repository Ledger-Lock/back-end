package tech.eyadsharkawy.ledgerlock.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.payment.AdminDailyTotalsDtos.DailyTotalsResponse;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@Tag(
    name = "Admin Dashboard",
    description =
        "Daily financial totals, fees, commissions, and failures per biller (ADMIN only).")
class AdminDashboardController {

  private static final String MEDIA_JSON = "application/json";

  private final AdminDailyTotalsService dailyTotalsService;

  AdminDashboardController(AdminDailyTotalsService dailyTotalsService) {
    this.dailyTotalsService = dailyTotalsService;
  }

  @GetMapping("/daily-totals")
  @Operation(
      summary = "Get daily financial totals",
      description =
          "Returns daily aggregated payment counts, volumes, fees earned, agent commissions paid,"
              + " and failure counts grouped by biller for the given accounting date (defaults to"
              + " today in the configured accounting timezone).")
  @ApiResponse(responseCode = "200", description = "Daily totals returned")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid date format (expected YYYY-MM-DD)",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "401",
      description = "Authentication required",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  @ApiResponse(
      responseCode = "403",
      description = "ADMIN role required",
      content = @Content(mediaType = MEDIA_JSON, schema = @Schema(type = "object")))
  DailyTotalsResponse getDailyTotals(
      @Parameter(description = "Target accounting date (YYYY-MM-DD); defaults to today")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate date) {
    return dailyTotalsService.getDailyTotals(date);
  }
}
