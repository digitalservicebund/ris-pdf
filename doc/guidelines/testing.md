# Testing

## Tech Stack

We use the standard Spring Boot testing ecosystem, adapted to our modular ETL architecture:

- **JUnit 5** as the testing framework.
- **AssertJ** for fluent, readable assertions.
- **Mockito** for mocking dependencies in unit tests.
- **Testcontainers** for integration testing with real infrastructure:
    - **Adobe S3Mock (via Testcontainers)** to mock the S3 API for our JurisImport and Publication modules. It provides
      a lightweight, fast-booting S3-compliant API.
- **ArchUnit** for verifying architectural constraints and module boundaries.

Quality gates and test coverage thresholds (e.g. minimum 80% coverage overall and for new code) are enforced
automatically via SonarQube in the CI/CD pipeline.

## Test Boundaries: Unit vs. Integration Tests

To maintain a fast, reliable and maintainable test suite, we strictly separate the responsibilities of our tests. We do
not test business logic in integration tests and we do not test framework wiring in unit tests.

Please adhere to the following boundaries:

### 1. Unit Tests (happy path, edge cases and errors)

Unit tests are the safety net for our business rules. Since they are fast and isolated (meaning that all
dependencies are mocked, except pure utility classes like `DateUtil`), this is the only place where we
perform exhaustive testing.

* **Focus:** **The internal part of the module** (core business logic, domain models and service layers).
* **Scope:** **All edge cases, error states and exceptions.**
* **Rule of thumb:** If a method can fail in five different ways, there should be five unit tests covering those
  specific failures, plus the happy path.

### 2. Integration Tests (happy path and error flow)

While individual modules might work perfectly in isolation, we need to guarantee they communicate correctly with one
another.

* **Focus:** The complete end-to-end data flow.
* **Scope:** **Happy Path and general Error Flow.**
* **Goal:** Prove that the wiring and the system as a whole can successfully process data from start to finish.

### 3. Architecture Tests: Structural Integrity & Rules

While unit and integration tests verify the *behavior* of our system, architecture tests verify its *structure*. They
act as an automated safeguard against architectural drift and enforce our design principles.

* **Focus:** Package dependencies, layer boundaries and cyclic dependencies.
* **Scope:** The entire codebase.
* **Goal:** Prove that architectural rules are strictly respected. For example, they ensure that our internal domain
  logic never depends on API or infrastructure packages, guaranteeing that our architecture remains clean, decoupled and
  maintainable over time.

## Integration Test Context

To maintain fast test execution times and keep tests reliable and isolated, follow these context and database management
principles:

- **Extend `BaseIntegrationTest`:** All integration tests should `extend BaseIntegrationTest`.
- **Avoid `@MockBean`:** Do not use `@MockBean` in your individual integration test classes, as this dirties the context
  and forces
  Spring to create a completely new ApplicationContext for that test.
- **Use `@SpyBean` centrally:** If mocking is necessary for integration tests (e.g. for external infrastructure), add a
  `@SpyBean` centrally within the `BaseIntegrationTest`. This ensures the modified context is shared
  across all tests.

## Test Directory Structure

Since we use a single Gradle project, all tests reside within the standard `src/test/java` directory. We do not use
separate source sets for integration tests. Instead, we organize our tests strictly by module and package, mirroring the
structure of `src/main/java`. Shared setup classes for the such as `BaseIntegrationTest` and test container
initilization reside in a separate `base` package, while shared test utility classes reside in a `util` package.

This approach keeps tests close to the code they verify and makes it immediately obvious which architectural layer is
being tested.

### Directory Layout Example

The test directory should be structured as follows:

```text
src/test/java/de/bund/digitalservice/ris/data_import/
├── architecture/                   <-- 3. Architecture Tests
│   └── ModuleDependenciesTest.java
├── integration/                    <-- 2. Integration Tests
│   │   └── ImportIntegrationTest.java
└── common/
    └── api/                   
        └── RunIdProviderTest.java <-- 1. Unit Tests
```

### Rules for Test Placement:

1. **Unit Tests:** Must be placed exactly in the same package path as the class under test.
2. **Integration Tests:** Should be placed in a dedicated `integration` package.
4. **Architecture Tests:** Should be placed in a dedicated top-level `architecture` package to analyze the entire
   codebase.

## Test Structure & Naming & Mocking

### Class Naming Conventions

- **Unit Tests:** Suffix with `Test` (e.g. `DocumentTransformerTest`).
- **Integration Tests:** Suffix with `IntegrationTest` (e.g. `PublicationPipelineIntegrationTest`).

### Grouping Tests with @Nested

To maintain a clean and readable test structure, especially for classes with complex state or multiple methods, use
JUnit 5's `@Nested` annotation. Group tests logically by the method being tested.

- **Rule:** Apply `@Nested` inner classes when testing multiple scenarios for the same method. Name the nested class
  after the method being tested.

```java
class PublicationServiceTest {

  @Nested
  class Publish {
    @Test
    void testPublish_validTransformedDto_uploadsLdmlToBucket() {
    }

    @Test
    void testPublish_s3UploadFails_throwsPublicationException() {
    }
  }
}
```

### Unit Test Naming Convention

Test methods are not commented; their names describe the tested behavior. The convention is derived from Martin
Fowler's 2013 Given-When-Then article.

**Structure:** `test[When]_[given]_[then]()`, with `When` replaced by the name of the method being tested.

- **When:** The exact name of the method being tested. This naturally groups all tests for a specific method
  together in test reports.
- **given:** The specific conditions, inputs and state provided to the method (e.g. `validAmount`,
  `nullPointer`, `emptyList`).
- **then:** What the method should do, return or throw under these specific conditions.

Separate the parts with underscores. Write the `given` and `then` parts in lowerCamelCase, beginning with a lowercase
letter after each underscore. The method name follows the `test` prefix, as in `testTransform`.

**Examples:**

- ✅ `testTransform_emptySource_throwsException()`
- ✅ `testWithdraw_validAmount_decreasesBalance()`
- ✅ `testWithdraw_negativeAmount_throwsIllegalArgumentException()`
- ❌ `testWithdrawNegativeAmount()` (Doesn't separate the scenario and expected behavior)
- ❌ `testWithdraw()` (Too vague, doesn't explain the scenario)
- ❌ `withdrawTest2()` (Provides no context whatsoever)

### Arrange-Act-Assert (AAA)

Inside the test method, organize your code using the Arrange-Act-Assert (AAA) pattern. Use blank lines to separate the
setup, the execution, and the verification steps to maximize readability.

#### Example:

```java

@Test
void testPublish_validTransformedDto_uploadsLdmlToBucket() {
  TransformedDto TransformedDto = TransformedDtoTestDataFactory.createValidTransformedDto();

  PublicationResult result = publicationService.publish(TransformedDto);

  assertThat(result.isSuccess()).isTrue();
  assertThat(s3Client.objectExists("target-bucket", result.getS3Key())).isTrue();
}
```

### Mocking in Unit Tests

To maintain a clean and well readable test structure, we follow a hybrid approach for instantiating mocks:

* Use `@ExtendWith(MockitoExtension.class)` as standard: Always prefer the JUnit 5 extension for unit tests.
* Use `@Mock` and `@InjectMocks` for class dependencies: Define the core dependencies of your System Under Test
  declaratively as class fields.
* Use `Mockito.mock()` only locally: Reserve the static `mock()` method strictly for local variables inside a specific
  test method (e.g. when mocking a specific parameter or return value that is only relevant for a single edge case). Do
  not use it in the `@BeforeEach` setup for global dependencies.

## Testing Logs

As defined in our logging concepts, we use structured JSON logging with MDC context and specific log keys.
As a general rule, we do not test log outputs. This is because a comprehensive logging and monitoring concept will be
introduced at a later stage and the logs will ultimately be persisted in the database.

However, when it is specifically valuable or required, use the following pattern:

- When an operation must produce a specific audit log (e.g. `juris_import.document.deleted-by-csv`), write a test to
  verify this log event.
- Use Spring Boot's `OutputCaptureExtension` in your tests to assert that the correct `log-key` and MDC arguments are
  emitted.

## Allure Test Report & Jira Integration

All tests are automatically recorded in an Allure Test Report. To enable better external quality assurance, the tests
should be linkable to the respective Epic and Story in Jira.

For this purpose, the `@Epic` and `@Issue` annotations (from the Allure framework) must be used.

### Example

```java
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import org.junit.jupiter.api.Test;

@Epic("EPIC-123") // Class-level link to the Jira Epic
class DocumentTransformerTest {

  @Test
  @Issue("STORY-456")
    // Method-level link to the Jira Story
  void testTransform_validDocument_returnsTransformedDto() {
    // ...
  }
}
```