package tech.eyadsharkawy.ledgerlock.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerUpsert;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceDto;

@RestController
@RequestMapping("/api/v1")
@Tag(
    name = "Biller Catalog",
    description = "Browse active billers/services and manage biller catalog definitions.")
class BillerCatalogController {

  private static final String MEDIA_PROBLEM_JSON = "application/problem+json";
  private static final String DESC_BILLER_CODE = "Unique biller code (case-insensitive)";
  private static final String EXAMPLE_BILLER_CODE = "ELECTROCO";
  private static final String DESC_VALIDATION_ERROR = "Invalid request payload or validation error";
  private static final String DESC_BILLER_NOT_FOUND = "Biller not found";
  private static final String DESC_ADMIN_REQUIRED = "ADMIN role required";

  private final BillerCatalogService service;

  BillerCatalogController(BillerCatalogService service) {
    this.service = service;
  }

  @GetMapping("/billers")
  @Operation(
      summary = "List active billers",
      description =
          "Returns all active billers together with their active services and input fields.")
  @ApiResponse(responseCode = "200", description = "Active billers retrieved")
  List<BillerDto> list() {
    return service.listActive();
  }

  @GetMapping("/billers/{code}")
  @Operation(
      summary = "Get active biller",
      description = "Returns details and active services for a single active biller by code.")
  @ApiResponse(responseCode = "200", description = "Active biller retrieved")
  @ApiResponse(
      responseCode = "404",
      description = "Active biller not found",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  BillerDto get(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code) {
    return service.getActive(code);
  }

  @GetMapping("/billers/{code}/services")
  @Operation(
      summary = "List active biller services",
      description = "Returns active services and required input fields for an active biller.")
  @ApiResponse(responseCode = "200", description = "Active services retrieved")
  @ApiResponse(
      responseCode = "404",
      description = "Active biller not found",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  List<ServiceDto> services(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code) {
    return service.getActive(code).services();
  }

  @GetMapping("/admin/billers")
  @Operation(
      summary = "List all billers (admin)",
      description = "Returns all billers in the catalog, including disabled billers and services.")
  @ApiResponse(responseCode = "200", description = "All billers retrieved")
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  List<BillerDto> listAll() {
    return service.listAll();
  }

  @GetMapping("/admin/billers/{code}")
  @Operation(
      summary = "Get biller (admin)",
      description =
          "Returns full catalog details for any biller by code, regardless of active status.")
  @ApiResponse(responseCode = "200", description = "Biller retrieved")
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_BILLER_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  BillerDto adminGet(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code) {
    return service.get(code);
  }

  @PostMapping("/admin/billers")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Create biller",
      description = "Registers a new biller definition with its communication protocol.")
  @ApiResponse(responseCode = "201", description = "Biller created")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  BillerDto create(@Valid @RequestBody BillerUpsert request) {
    return service.create(request);
  }

  @PutMapping("/admin/billers/{code}")
  @Operation(
      summary = "Update biller",
      description = "Updates the name and protocol of an existing biller.")
  @ApiResponse(responseCode = "200", description = "Biller updated")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_BILLER_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  BillerDto update(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code,
      @Valid @RequestBody BillerUpsert request) {
    return service.update(code, request);
  }

  @PostMapping("/admin/billers/{code}/enable")
  @Operation(
      summary = "Enable biller",
      description = "Marks a biller as active so it appears in public catalog queries.")
  @ApiResponse(responseCode = "200", description = "Biller enabled")
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_BILLER_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  BillerDto enable(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code) {
    return service.setActive(code, true);
  }

  @PostMapping("/admin/billers/{code}/disable")
  @Operation(
      summary = "Disable biller",
      description = "Marks a biller as inactive and hides it from public catalog queries.")
  @ApiResponse(responseCode = "200", description = "Biller disabled")
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_BILLER_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  BillerDto disable(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code) {
    return service.setActive(code, false);
  }

  @PostMapping("/admin/billers/{code}/services")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Add biller service",
      description = "Adds a new service and its input field schema to an existing biller.")
  @ApiResponse(responseCode = "201", description = "Service created")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_BILLER_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  ServiceDto addService(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code,
      @Valid @RequestBody ServiceDto request) {
    return service.addService(code, request);
  }

  @PutMapping("/admin/billers/{code}/services/{serviceCode}")
  @Operation(
      summary = "Update biller service",
      description = "Updates amount bounds, active flag, and input fields of a biller service.")
  @ApiResponse(responseCode = "200", description = "Service updated")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_ADMIN_REQUIRED,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Biller or service not found",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  ServiceDto updateService(
      @Parameter(description = DESC_BILLER_CODE, example = EXAMPLE_BILLER_CODE) @PathVariable
          String code,
      @Parameter(description = "Service code under the biller", example = "ELECTRICITY")
          @PathVariable
          String serviceCode,
      @Valid @RequestBody ServiceDto request) {
    return service.updateService(code, serviceCode, request);
  }
}
