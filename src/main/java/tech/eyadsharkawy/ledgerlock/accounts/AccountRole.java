package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.media.Schema;

/** Roles supported by the self-contained LedgerLock authentication model. */
@Schema(description = "RBAC role assigned to a LedgerLock account.")
public enum AccountRole {
  CUSTOMER,
  AGENT,
  SUPPORT,
  ADMIN
}
