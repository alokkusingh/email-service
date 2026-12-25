# Read-only startup integration checks

The opt-in `integration-readonly` profile validates transaction-email persistence and service mapping against the production MySQL schema. It is an operational one-off check, not a normal service mode.

## Safety requirements

- Run only in a controlled, temporary workload with both `prod` and `integration-readonly` active. Do not add this profile to the regular Deployment.
- Provide `EMAIL_INTEGRATION_READONLY_DB_USERNAME` and `EMAIL_INTEGRATION_READONLY_DB_PASSWORD` from a dedicated secret. The account must have `SELECT` privileges only on `home-stack`; do not use the normal application account or `root`.
- The profile refuses to start without those values, requires the configured production MySQL URL and a non-root account, sets the connection read-only, and validates the existing schema without applying DDL.
- The profile runs no web server, startup notification, scheduler, inbound mail flow, failed-mail retry flow, or email-sending service/controller. It makes no writes and never logs transaction contents.
- After a successful run, the profile sends an aggregate-only report to `EMAIL_INTEGRATION_REPORT_TO` (default `alok.ku.singh@gmail.com`) using the configured SMTP credentials. Failed checks also attempt a failure report; if report delivery fails, a successful check run is marked failed, while a test failure remains the primary failure.
- The report includes check status, aggregate row counts, elapsed time, and completion time, but no transaction contents or identifiers. SMTP egress and `SPRING_MAIL_USERNAME`/`SPRING_MAIL_PASSWORD` must be available to the isolated workload.
- Stop/remove the temporary workload after the startup summary. A failure is fatal and reports only the check stage and exception type.

## Run

Build the service, then start a temporary process with the two profile names and secret variables supplied by the deployment secret mechanism:

```bash
SPRING_PROFILES_ACTIVE=prod,integration-readonly java -jar target/email-service-2.0.0.jar
```

The two `EMAIL_INTEGRATION_READONLY_DB_*` variables must already be injected from the deployment secret mechanism; do not put their values in shell history or process arguments.

Do not paste credentials into chat or commit them. The check reads at most 100 newest verified and 100 newest unverified transactions, compares repository results with service DTO mapping, and repeats the service reads in the same read-only transaction. Empty result groups pass. The summary contains only row and null/boundary-value counts.

Run the isolated tests without production credentials using `./mvnw test` (or `mvn test`). The production startup profile is not exercised by the automated test suite.

## Kubernetes Job

`k8s/email-integration-readonly-job.yaml` defines an isolated, one-off Job. Before creating it, provision `email-integration-readonly-db` in `home-stack` with `username` and `password` keys for a dedicated non-root MySQL account that has only `SELECT` privileges on `home-stack`. Do not point this Job at the regular application or root credentials. The Job also expects the existing `home-email-cofig` ConfigMap, `audit-secrets/api-key`, SMTP configuration, and the cluster's database-access network policy labels.

The manifest uses a generated Job name so completed runs do not block later runs. Create it and capture its name with:

```bash
JOB=$(kubectl -n home-stack create -f k8s/email-integration-readonly-job.yaml -o name)
kubectl -n home-stack wait --for=condition=complete "$JOB" --timeout=900s
kubectl -n home-stack logs "$JOB"
```

The image tag is intentionally explicit; update it to a built and published service image before running a newer source revision. Finished Jobs expire after 24 hours.