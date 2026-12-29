# Financial Ledger and Risk Rules

This document records the payment execution rules implemented by the financial lifecycle module. Amounts are EGP
`BigDecimal` values stored as `NUMERIC(19,2)` and rounded with `HALF_UP` at fee calculation boundaries. Domain values
are checked against the database precision before any wallet balance or recovery state changes, so an invalid posting
cannot leave a partially mutated aggregate.

## Payment execution

1. Authenticate the customer or agent and require the request initiator to match the authenticated actor.
2. Validate that the target biller and service are active in the biller catalog and lock the payer/initiator user rows
   in deterministic UUID order to serialize risk checks.
3. Resolve the fee and commission using the existing fee strategies. Fraud limits apply to the bill principal; wallet
   availability and the hold include principal plus service fee.
4. Create or replay the payment by its idempotency key. A replay must match payer, initiator, biller, category, customer
   identifier, and principal amount; server-generated `paymentReference` values on retries are ignored and the original
   stored payment reference is returned. Reuse with different intent data is rejected.
5. Run account status, velocity, single-payment (using the stricter of global and service-specific bounds), and daily
   limit rules before placing a wallet hold.
6. Record the hold and state transition atomically. Dispatch (`SENT_TO_BILLER`), `UNKNOWN` marking, completion, and
   failure transitions require either the payment initiator or `ADMIN`/`SUPPORT` (via
   `SecurityActorProvider.runAsSystem` for background callbacks/re-queries, which audits under the seeded system actor
   `00000000-0000-0000-0000-000000000001`). Ambiguous outcomes remain `UNKNOWN` with the hold intact.
7. On confirmed success, capture the hold, recognize fee revenue, and credit agent commission once. Publish completion
   events only after commit.
8. On confirmed failure, release the hold and transition through `FAILED` to `REFUNDED`. `UNKNOWN` is never
   automatically refunded. For a completed payment, only its payer can create a `REFUND_REQUESTED` transition; the
   request moves no money. `SUPPORT` must approve or reject with a non-blank reason. Rejection returns the payment to
   `COMPLETED`; approval reverses the principal, fee revenue, and agent commission atomically before transitioning to
   `REFUNDED`. Refund request, rejection, and approval events publish only after commit. Repeating the same pending
   payer request is idempotent, and approval after settlement returns the prior result without duplicate postings.

## Ledger postings

Wallet rows are serialized with pessimistic write locks. Wallet balances are projections of immutable entries:

| Operation                           | Customer wallet                           | Agent wallet                                                                               | Platform / recovery account                                  |
|:------------------------------------|:------------------------------------------|:-------------------------------------------------------------------------------------------|:-------------------------------------------------------------|
| Top up                              | `TOP_UP` credit                           | —                                                                                          | —                                                            |
| Reserve payment                     | `HOLD` moves available to held            | —                                                                                          | —                                                            |
| Confirmed success                   | `CAPTURE` consumes held funds             | `AGENT_COMMISSION` credit when applicable                                                  | `FEE_REVENUE` recognizes the service fee                     |
| Confirmed failure                   | `RELEASE` returns held funds to available | —                                                                                          | —                                                            |
| Completed-payment refund approval   | `REFUND` credits principal and fee        | `COMMISSION_REVERSAL` debits available commission, recording any shortfall as a receivable | `REFUND` entry on `PLATFORM_FEE_REVENUE` offsets fee revenue |
| Future commission after a shortfall | —                                         | Commission is credited net of recovered receivable                                         | `COMMISSION_RECOVERY` records the recovered amount           |

The net platform fee position is fee revenue less refunded fees, less commission expense, plus commission reversals.
An agent wallet is never allowed to become negative; unpaid commission reversals remain collectible receivables.
Every wallet movement and system posting has a corresponding immutable audit record with actor, action, entity, time,
and
reason.

## Limits and velocity

- Single-payment and daily limits are evaluated against principal, not the fee-inclusive wallet hold.
- Daily totals use payments initiated in the configured `ledgerlock.fraud.accounting-zone` and count `FUNDS_HELD`,
  `SENT_TO_BILLER`, `COMPLETED`, and `UNKNOWN`; rejected and failed/refunded payments do not consume daily allowance.
- Velocity attempts are counted per initiating actor over the configured rolling window. The configured maximum is
  enforced before a hold; crossing the threshold blocks that actor until the configured `blocked-until` time.
- The stricter applicable global or service-specific limit is enforced via `ServiceAmountBounds`.

## Persistence and module boundaries

`accounts` owns wallet and ledger persistence; `audit` owns audit persistence; `fraud` composes ordered rules; and
`payment` coordinates transitions and after-commit events. Entities and repositories remain package-private. Lock
acquisition follows a strict DAG (`advisory(idempotencyKey)` -> `payments` -> `users` in UUID order ->
`agent_commission_recoveries` -> `wallets`) to prevent deadlocks under concurrency. Migrations V4 through V6 introduce
account, ledger, audit, recovery, and payment-intent tables, immutable database triggers, the seeded system actor, and
database checks that restrict ledger movement types to wallet or system accounts, building on the biller catalog
migrations V2 and V3 already present on `main`.
