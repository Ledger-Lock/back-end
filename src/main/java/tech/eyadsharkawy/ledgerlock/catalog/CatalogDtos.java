package tech.eyadsharkawy.ledgerlock.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Public data transfer objects and validation rules exposed by the catalog module. */
public final class CatalogDtos {

  private CatalogDtos() {}

  /** Definition of one required or optional input field for a biller service. */
  @Schema(description = "Dynamic input field schema for a biller service.")
  public record FieldDto(
      @Schema(description = "Machine field key", example = "meterNumber") @NotBlank String name,
      @Schema(description = "Human-readable field label", example = "Meter Number") @NotBlank String label,
      @Schema(description = "Optional validation regex pattern", example = "^[0-9]{10}$")
          String pattern,
      @Schema(description = "Whether the field must be provided by the caller", example = "true")
          boolean required) {}

  /** Public view and upsert payload for a service offered by a biller. */
  @Schema(description = "Biller service definition including amount limits and input fields.")
  public record ServiceDto(
      @Schema(description = "Unique service code within the biller", example = "ELECTRICITY")
          @NotBlank String code,
      @Schema(description = "Display name of the service", example = "Electricity Bill") @NotBlank String name,
      @Schema(description = "Minimum allowed payment amount in EGP", example = "5.00")
          @NotNull @DecimalMin("0.01") BigDecimal minAmount,
      @Schema(description = "Maximum allowed payment amount in EGP", example = "10000.00")
          @NotNull @DecimalMin("0.01") BigDecimal maxAmount,
      @Schema(description = "Whether the service is currently enabled", example = "true")
          Boolean active,
      @Schema(description = "Ordered input fields required to inquire or pay this service") @Valid List<FieldDto> fields) {}

  /** Public view of a biller and its configured services. */
  @Schema(description = "Biller catalog entry and its configured services.")
  public record BillerDto(
      @Schema(description = "Internal biller UUID") UUID id,
      @Schema(description = "Unique biller code", example = "ELECTROCO") String code,
      @Schema(description = "Biller display name", example = "ElectroCo") String name,
      @Schema(description = "Integration protocol used to communicate with the biller")
          BillerProtocol protocol,
      @Schema(description = "Whether the biller is active in the catalog", example = "true")
          boolean active,
      @Schema(description = "Services offered by this biller") List<ServiceDto> services) {}

  /** Request payload to create or update a biller definition. */
  @Schema(description = "Payload to create or update a biller in the catalog.")
  public record BillerUpsert(
      @Schema(description = "Unique biller code", example = "ELECTROCO") @NotBlank String code,
      @Schema(description = "Biller display name", example = "ElectroCo") @NotBlank String name,
      @Schema(description = "Integration protocol", example = "REST_JSON") @NotNull BillerProtocol protocol) {}

  /** Compact summary of the parent biller attached to {@link ServiceRules}. */
  public record BillerSummary(String code, BillerProtocol protocol, boolean active) {}

  /** Detached service validation rules consumed by the biller integration module. */
  public record ServiceRules(
      UUID serviceId,
      BillerSummary biller,
      String serviceCode,
      boolean serviceActive,
      BigDecimal minAmount,
      BigDecimal maxAmount,
      List<FieldDto> fields) {

    /** Returns the normalized biller code. */
    public String billerCode() {
      return biller.code();
    }

    /** Returns the parent biller protocol. */
    public BillerProtocol protocol() {
      return biller.protocol();
    }

    /** Returns whether the parent biller is active. */
    public boolean billerActive() {
      return biller.active();
    }

    /** Validates caller-supplied input fields against the configured required flags and regexes. */
    public List<String> validateFields(Map<String, String> input) {
      List<String> errors = new ArrayList<>();
      for (FieldDto field : fields) {
        String value = input == null ? null : input.get(field.name());
        if (value == null || value.isBlank()) {
          if (field.required()) {
            errors.add(field.name() + " is required");
          }
          continue;
        }
        if (field.pattern() != null
            && !field.pattern().isBlank()
            && !value.matches(field.pattern())) {
          errors.add(field.name() + " has an invalid format");
        }
      }
      return errors;
    }
  }
}
