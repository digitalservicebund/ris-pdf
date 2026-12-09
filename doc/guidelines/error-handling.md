# Error Handling

## Core Principles

1. **Classify, don't just report.** A thrown exception should tell the catcher what *kind* of problem occurred
   (recoverable vs. fatal) so handling logic can be written generically, not inferred from a message string or an
   `instanceof` chain.
2. **Custom exceptions only for different consequences** Only introduce a custom exception, if it is handled in a different way:
   1. ❌ `DoknrMissingException` + `ErlassdatumMissingException` -> both will lead to the same result -> doc cannot be migrated
   2. ✅ `UnrecoverableMigrationException` -> doc cannot be migrated, but the job can continue with the next document
   3. ❌ `ImageMissingException` + `FussnoteTextMissingException` -> both will lead to the same result -> doc cannot be migrated
   4. ✅ `RecoverableMigrationException` -> doc can be migrated, the error can be ignored or a value skipped
3. **Preserve the cause chain.** Always wrap with a meaningful message and the original cause:
   `throw new XException("...", e)`.
4. **One exception, one log.** Log a failure once, at the layer that handles it, not at every layer it passes through.
   See [logging.md §3](logging.md#3-exception-logging).
5. **Don't catch broadly.** Avoid `catch (Exception e)` or `catch (RuntimeException e)`, name the exceptions you
   actually expect.

## Exception Hierarchy

For now, we use one base domain exception `de.bund.digitalservice.ris.data_import.common.api.RisException`. We do
without module-specific exceptions until a concrete need appears.

Fatal (run time) exceptions (e.g. database not available) will crash the application and are not wrapped by domain
exceptions.

### Custom vs. built-in exceptions

**Use a custom exception** when the failure is a domain/business outcome that some part of the system needs to react to
differently (skip, retry, crash, alert).

**Use a built-in exception** when the failure is a programming error (e.g. `NullPointerException`)
or a technical/infrastructure failure (e.g. `PSQLException`) that nothing downstream needs to distinguish - these don't
need wrapping if they're going to crash the job anyway.

> [!NOTE]
> This "no need to wrap" rule assumes the exception is caught by the job's top-level handler (see
> below). If a technical exception like `PSQLException` can occur somewhere with per-item recovery
> (e.g. one bad row in a batch insert), it should still be caught and classified there as usual.

### Checked vs. unchecked

We follow
Oracle's [guideline](https://docs.oracle.com/javase/tutorial/essential/exceptions/runtime.html#:~:text=Here's%20the%20bottom%20line%20guideline,make%20it%20an%20unchecked%20exception.):
> If a client can reasonably be expected to recover from an exception, make it checked; if not, make it unchecked.

| Example              | Checked?                 |
|----------------------|--------------------------|
| Malformed input      | ✅ checked (recoverable) |
| Database unavailable | ❌ unchecked (fatal)     |

## Boundaries & Handling

- **Wrap at the boundary**, not at every layer - catch technical/built-in exceptions where they occur and translate them
  into a domain exception once, close to the source.
- **"Last line of defense" handler** per Kubernetes job entrypoint (Import / Transformation / Publication) catches
  anything unhandled, logs it, and decides the job's outcome.
- **`@ControllerAdvice` / `@ExceptionHandler`** for rest service

## Relationship to Logging

Log each error once, where it's handled, and preserve the cause chain. `ERROR` is reserved for alerts.
See [logging.md](logging.md#3-exception-logging) for details.

## Testing Implications

Unit tests cover every error path exhaustively. Integration tests cover general error handling (one representative
failure), not every possible constellation. See [testing.md](testing.md) for details.