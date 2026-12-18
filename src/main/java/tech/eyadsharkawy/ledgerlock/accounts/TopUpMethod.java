package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.media.Schema;

/** Supported wallet top-up funding methods. */
@Schema(description = "Funding channel used for a wallet top-up.")
public enum TopUpMethod {
  CARD_SIMULATED,
  AGENT_CASH
}
