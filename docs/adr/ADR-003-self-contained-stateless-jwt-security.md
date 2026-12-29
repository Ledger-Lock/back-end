# ADR-003: Self-Contained Stateless JWT Security and System Actor Execution

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

LedgerLock enforces role-based access control across `CUSTOMER`, `AGENT`, `SUPPORT`, and `ADMIN` actors and requires a
non-null `actorId` UUID on every `audit_logs` entry. Deploying an external Identity Provider (such as Keycloak) would
increase Docker Compose memory footprint and slow local/CI startup, while background workers (async TopUpNet webhooks,
NetCo result ingestion, scheduled `UNKNOWN` re-queries) lack an interactive user HTTP session.

## Decision

- Use self-contained Spring Security stateless JWT authentication backed by the local `users` table (`FR-29`) rather
  than an external IdP.
- Centralize actor extraction and authorization checks in `SecurityActorProvider` (`requireActorId`, `requireRole`,
  `requireActorOrRole`).
- Execute background settlement callbacks and scheduled `UNKNOWN` re-queries through
  `SecurityActorProvider.runAsSystem(...)`, which binds the seeded system actor UUID
  (`00000000-0000-0000-0000-000000000001`) for the scope of the operation and restores the previous `SecurityContext` in
  `finally`.
- Provide an opt-in, non-production `DevActorHeaderFilter` (`@Profile("!prod")`, disabled by default via
  `ledgerlock.security.dev-header-auth-enabled=false`) solely to support local development and load testing alongside
  the wired JWT authentication flow.

## Consequences

- **Positive:** Lightweight single-stack Docker Compose startup for development, CI, and grading; consistent
  `audit_logs` attribution for both human actors and automated settlement jobs.
- **Negative:** `DevActorHeaderFilter` must remain strictly disabled in production (`@Profile("!prod")` enforces this at
  the bean registration level).
