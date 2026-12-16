package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

/** Asynchronous webhook payload sent by TopUpNet when a top-up reaches a terminal state. */
public record TopUpNetCallback(
    @NotBlank String reference,
    @NotBlank String status,
    @JsonProperty("topup_id") String topupId,
    @JsonProperty("error_code") String errorCode,
    String message) {}
