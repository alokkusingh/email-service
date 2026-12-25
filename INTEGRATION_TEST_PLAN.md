# Email Service Startup Integration Test Plan

## Goal

Add an opt-in Spring profile that runs broad integration checks during application startup against real `email_transaction` data in the production MySQL database. The checks exercise the service and repository layers, remain strictly read-only, and never send email or run scheduled work.

## Agreed Scope

- Use production MySQL data, but do not insert, update, or delete database records.
- Run checks through `TransactionEmailService` and `TransactionEmailRepository`; HTTP endpoints and authentication are out of scope.
- Enable the checks only when the dedicated `integration-readonly` Spring profile is active alongside the production datasource profile.
- Treat this as an operational startup validation mode, not as a replacement for isolated automated unit tests.

## Proposed Design

1. Add an `integration-readonly` profile configuration and an application-startup runner guarded by that profile. The profile only enables the runner and its safety settings; production datasource configuration remains the source of the database URL.
2. Require dedicated integration datasource credentials supplied through environment/secret configuration. These credentials must belong to a MySQL account with `SELECT` privileges only. Do not silently fall back to the regular application credentials when the read-only credentials are absent.
3. Before running assertions, verify that the expected production datasource is selected and that all check operations execute in read-only transactions. Fail startup if required opt-in or safety configuration is missing.
4. Execute bounded, deterministic reads through the existing repository and service methods. Prefer paging or limited queries so the startup checks do not scan or load the full production table.
5. Keep scheduled tasks, startup notifications, and all mail-delivery paths disabled while the profile is active. The profile must not alter their production behavior when it is inactive.
6. Emit a concise pass/fail summary and non-sensitive counts only. Never log email addresses, message bodies, transaction contents, SQL bind values, or other production record details.

## Coverage Plan

The runner should cover the real database mappings and every read path used by `TransactionEmailService`, subject to bounded query limits:

- Spring context startup and datasource connectivity under the production configuration.
- Entity-to-table mapping and repository query execution against existing `email_transaction` records.
- Verified and unverified transaction query paths, including their expected filtering behavior.
- Service-level transformations for both record groups, confirming the returned shape/counts are consistent with repository results without logging record data.
- Empty-result behavior, so a database with no matching records is treated as a valid result rather than a test failure.
- Null/optional database fields and boundary values represented by available rows, ensuring mapping and transformation code handles them safely.
- Repeated execution of the bounded reads to detect non-deterministic query or transaction behavior without changing stored data.

Where production data does not contain a needed edge case, report that coverage as unavailable rather than creating or modifying a production row. Cover such cases with separate isolated automated tests using test fixtures or an in-memory database.

## Side-Effect and Data-Safety Requirements

- The dedicated database account is the primary write-prevention boundary; Spring read-only transaction hints are an additional safeguard, not a substitute for restricted database grants.
- Do not invoke methods that send, queue, retry, or mark emails as processed.
- Disable task scheduling and startup email notifications in the profile, and verify those paths are not invoked by the runner.
- Use bounded read queries and avoid unnecessary repeated scans to limit production database load.
- Do not include production values in logs, assertion messages, reports, or exception output. A failure should identify the check name and technical cause without disclosing record contents.
- Do not run this profile automatically in normal deployments; activation must be explicit and limited to an intentional validation startup.

## Implementation Steps

1. Inspect the existing `TransactionEmailService`, repository methods, entity fields, startup hooks, mail integrations, and scheduler configuration; map each read method to a safe check and identify all startup/scheduled side effects.
2. Add the opt-in profile, profile-specific read-only datasource credential requirements, and fail-closed startup runner.
3. Disable scheduling and all outbound mail/startup notification behavior only while the profile is active.
4. Add isolated automated tests for the runner's pass/fail behavior, required safety configuration, profile gating, and side-effect suppression. Use test fixtures for cases absent from production data.
5. Validate the normal application profile remains unchanged, run the focused test suite, and perform a production-profile startup check only when the dedicated SELECT-only credentials are configured and use is explicitly scheduled.
6. Document how to activate the profile, required secret variables, expected summary output, and safe shutdown/rollback procedure.

## Acceptance Criteria

- The integration runner is not created or executed unless `integration-readonly` is explicitly active.
- With the profile enabled, the application fails closed if dedicated read-only credentials or required safety configuration are missing.
- Checks exercise the selected repository and service read paths using bounded production reads and do not write to MySQL.
- No startup notification, scheduled task, or outbound email is executed in this mode.
- Logs and summaries contain no email addresses, message bodies, or transaction record contents.
- Isolated automated tests cover profile gating, safety failures, side-effect suppression, and edge cases that cannot safely be manufactured in production.
- Normal production startup behavior is unchanged when the integration profile is inactive.