package tech.eyadsharkawy.ledgerlock.catalog;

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
  public record FieldDto(
      @NotBlank String name, @NotBlank String label, String pattern, boolean required) {}

  /** Public view and upsert payload for a service offered by a biller. */
  public record ServiceDto(
      @NotBlank String code,
      @NotBlank String name,
      @NotNull @DecimalMin("0.01") BigDecimal minAmount,
      @NotNull @DecimalMin("0.01") BigDecimal maxAmount,
      Boolean active,
      @Valid List<FieldDto> fields) {}

  /** Public view of a biller and its configured services. */
  public record BillerDto(
      UUID id,
      String code,
      String name,
      BillerProtocol protocol,
      boolean active,
      List<ServiceDto> services) {}

  /** Request payload to create or update a biller definition. */
  public record BillerUpsert(
      @NotBlank String code, @NotBlank String name, @NotNull BillerProtocol protocol) {}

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
