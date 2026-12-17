# LedgerLock Performance Test Suite & Results

## Target Specification (`docs/requirements.md` NFR)

- **Throughput:** Sustain **100 payments/second for 60 seconds** (6,000 total payments) against built-in mock billers.
- **Latency:** `p95 < 500 ms` on `POST /api/v1/payments`.
- **Correctness:** `0` negative wallet balances, `0` double charges (`CAPTURE`), and 100% ledger algebraic equality post-load.

## Load Test Artifacts

- `perf/seed-load-test-users.sql` — Seeds 1,500 `VERIFIED` customer accounts with `1,000,000.00` EGP wallet balances and matching `TOP_UP` ledger entries so 6,000 requests (~4 per user) remain below the 5-attempts-per-60s velocity threshold.
- `perf/payment-load-test.js` — k6 `constant-arrival-rate` script driving `100 req/s` for `60s` against `POST /api/v1/payments`.
- `perf/verify-ledger-invariants.sql` — Post-run PostgreSQL verification query checking `negative_wallet_count = 0`, `mismatched_wallet_count = 0`, and `duplicate_capture_count = 0`.

## Execution Runbook (Docker Compose + k6 Container)

1. Start PostgreSQL, Kafka, and the backend with mock billers and dev header auth enabled:

```bash
MOCK_BILLERS=true DEV_HEADER_AUTH=true docker compose up --build -d
```

2. Seed the 1,500 load-test customer wallets:

```bash
docker exec -i ledger-lock-postgres psql -U ledger_lock -d ledger_lock < perf/seed-load-test-users.sql
```

3. Run the k6 load test (`100 req/s` for `60s`):

```bash
docker run --rm -i --network host -v "${PWD}/perf:/perf" grafana/k6 run /perf/payment-load-test.js
```

*(On Windows/macOS Docker Desktop, pass `-e BASE_URL=http://host.docker.internal:8080` instead of `--network host`.)*

4. Verify post-load ledger invariants (all three counts must equal `0`):

```bash
docker exec -i ledger-lock-postgres psql -U ledger_lock -d ledger_lock < perf/verify-ledger-invariants.sql
```

### On-Demand GitHub Actions Execution

Trigger `.github/workflows/perf-test.yml` (`Actions -> Performance Load Test (k6) -> Run workflow`) with configurable `rate` (`100`), `duration` (`60s`), and `p95_threshold_ms` (`500`). The workflow boots the Compose stack with `MOCK_BILLERS=true` and `DEV_HEADER_AUTH=true`, seeds 1,500 wallets, executes `grafana/k6`, verifies `0,0,0` ledger invariants, and uploads `k6-summary.json` as a build artifact.

## Recorded Run Status

| Metric | Target | Current Status |
|:-------|:-------|:---------------|
| Script & seed readiness | Ready | Completed (`perf/payment-load-test.js`, `perf/seed-load-test-users.sql`, `perf/verify-ledger-invariants.sql`) |
| Sustained throughput (60s) | 100 payments/sec | Pending live execution (Docker Desktop daemon stopped in build environment) |
| Latency `p95` | `< 500 ms` | Pending live execution |
| Negative / mismatched / duplicate wallets | `0 / 0 / 0` | Pending live execution |
