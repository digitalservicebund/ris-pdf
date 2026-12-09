# Logging

We use structured application logs for monitoring, alerting, and auditability.

## Tech Stack

- **Facade:** [SLF4J](https://www.slf4j.org/) using a custom Logger via Lombok's `@CustomLog`
- **Implementation:** [Logback](https://logback.qos.ch/)
- **Format:** JSON (logstash-compatible)
- **Sink:** Grafana Loki
- **Appender config:** `src/main/resources/logback-spring.xml`

> [!TIP]
> To view logs locally in IntelliJ IDEA, use
the [pretty-json-log plugin](https://plugins.jetbrains.com/plugin/24693-pretty-json-log).

## Core Principles

### 1. Log outcomes, not steps

Prefer one result log per execution path (success, skipped, failed) instead of progress logs like "starting" or
"trying".

### 2. Keep logs queryable

Every relevant dynamic value must be emitted as structured key-value data, even if it also appears in the message.

### 3. Use shared keys

Use constants from `LoggingKeys` (or equivalent shared key definitions), never ad-hoc string literals.

## Log Format

Each log entry must contain:

1. **message**: Human-readable text for developers.
2. **log-identifier**: Stable technical identifier for dashboards and alerts.

### Log-identifier format

Use `<module>.<class-name>.<action>` in kebab-case segments.

Example: `publication.publication-service.documents-withdrawn`


## Implementation Rules

### 1. Always use RisLogger

`RisLogger` is a custom SLF4J wrapper which enforces setting a log-identifier and providing convenience methods 
to reduce boilerplate. Always use the `@CustomLog` annotation to get the correct logger, never the standard `@Slf4j`.  

### 2. Message arguments and key-value pairs

If a value appears in the message and should be queryable use the `.addMdcArgument()` convenience method, 
providing it as a key-value pair. This will automatically add it to the log as 

- as message argument, and
- as structured key-value field

When adding multiple values, make sure to include them in the order that you expect in the log message.

<!-- @formatter:off -->
```java
log.atInfo("some-module.some-class-name.some-identifier")
   .addMdcArgument(LoggingKeys.NUMBER_OF_DOCUMENTS, result.documentCount())
   .addMdcArgument(LoggingKeys.NUMBER_OF_ATTACHMENTS, result.attachmentCount())
   .log("Imported {} documents and {} attachments.");
```
<!-- @formatter:on -->

### 3. MDC usage

- Put shared values for a scope into MDC.
- Always clean up MDC values, ideally via `try (MDC.putCloseable(...))`.
- Do not re-declare MDC keys as `.addKeyValue(...)` or `.addMdcArgument()`.

> [!WARNING]
> Re-declaring existing MDC keys again with `.addKeyValue(...)` causes runtime failures.

<!-- @formatter:off -->
```java
try(var _ = MDC.putCloseable(LoggingKeys.DOKNR, importRecord.getDoknr())) {
  // ...
        
  log.atInfo("juris_import.record.deleted-by-csv")
    .addMdcArgument(LoggingKeys.RECORD_ID, importRecord.getId())
    .addArgumnt(docUnit.getDoknr())
    .log("Deleted document '{}' with id '{}'");
}
```
<!-- @formatter:on -->

### 4. Exception logging

Always attach the exception object by using `setCause(e)`, so stack traces are preserved.

When you want to add the exception message to the log message, use `setCauseArgument(e)` and make sure to add it
in the right order when adding multiple arguments.

<!-- @formatter:off -->
```java
log.atError("core.base-job-runner.run-failed")
   .addMdcArgument(CoreLoggingKeys.JOB_NAME, runnerName)
   .setCauseArgument(e)
   .log("Job execution failed for '{}': {}");
```
<!-- @formatter:on -->

### 5. Avoid duplicate error logs across layers

Log an exception at the layer where it is handled. If wrapping, keep the original cause (see
`doc/guidelines/error-handling.md`).

<!-- @formatter:off -->
```java
catch (InvalidArgumentException e) {
  // Do not log here, log where ImportException is handled (if log needed)
  // As the cause is set, the stacktrace will include the original stacktrace of e.
  throw new ImportException("Parsing date failed", e);
}
```
<!-- @formatter:on -->

### 6. Testing Logs

Do not test logs by default. Add log assertions only when they are essential for our processes (e.g. alerts, audit
events). Use `OutputCaptureExtension` when such verification is needed, also see [testing.md](testing.md#testing-logs))

## Level Guidelines

Default level is `INFO`.

- **DEBUG:** Single-item technical details inside batch operations (for troubleshooting).
- **INFO:** Aggregated info about the migration flow (e.g. per batch) or important operations that should be audited
  (e.g. withdrawing a document). Add numbers/metadata (e.g. duration, total, failed, skipped, etc.) where possible.
- **WARN:** Expected errors that we handle. Do not require immediate development effort.
    - Fachliche Fehler that can be resolved by the stakeholders. (e.g. malformatted date value)
    - Situations that might point to potential problems in the future (e.g. S3 retries needed -> if this increases a
      lot, we want to know before it becomes a problem.)
- **ERROR:** Each error log will cause a Grafana alert that is sent to our Slack channel. Only use this for actual
  unexpected errors that require us to take action. Examples:
    - functional/domain error: input format not supported such as malformed date format is not handled
    - non-functional/tech error: database connection is lost and retries failed.