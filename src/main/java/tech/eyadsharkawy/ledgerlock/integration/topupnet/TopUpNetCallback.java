package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Asynchronous webhook payload sent by TopUpNet when a top-up reaches a terminal state. */
@Schema(description = "Asynchronous webhook callback sent by TopUpNet.")
public record TopUpNetCallback(
    @Schema(description = "LedgerLock payment reference", example = "LL-20261217-0002") @NotBlank String reference,
    @Schema(description = "Terminal callback status (SUCCESS or FAILED)", example = "SUCCESS")
        @NotBlank String status,
    @Schema(description = "TopUpNet upstream transaction identifier", example = "TUN-5501")
        @JsonProperty("topup_id")
        String topupId,
    @Schema(description = "Error code supplied when status is FAILED") @JsonProperty("error_code")
        String errorCode,
    @Schema(description = "Optional status or failure description") String message) {}
