package tech.eyadsharkawy.ledgerlock.accounts.domain;

import io.swagger.v3.oas.annotations.media.Schema;

/** Customer verification tier used to resolve the applicable daily payment limit. */
@Schema(description = "Customer KYC verification tier governing daily payment limits.")
public enum VerificationLevel {
  BASIC,
  VERIFIED
}
