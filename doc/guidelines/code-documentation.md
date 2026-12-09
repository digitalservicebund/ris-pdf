# Code Documentation

## Principles

We follow a pragmatic, Clean Code approach to documentation that satisfies strict governance standards without
introducing noise.

Per project requirements, **all `public` classes, interfaces, enums, and `public` methods must have a Javadoc header
comment.**

However, to avoid useless documentation ("Javadoc for the sake of Javadoc"):

* **Explain purpose and context**: The top-level comment line must explain *why* the method/class exists or summarize
  high-level business logic, not just restate the method name in natural language.

### Good Example

* ✅ **Good (Clear summary line & Tags):**
  ```java
  /**
   * Parses a raw XML string into a structured document representation.
   *
   * @param rawXml UTF-8 encoded XML string conforming to the juris schema
   * @return empty Optional if the XML is malformed or unparseable
   */
  public Optional<Document> parse(String rawXml) { ... }
  ```

---

## Javadoc Rules by Context

### 1. Public Classes and Interfaces

Must have a Javadoc summary describing the core domain concept, architectural role, or main responsibility.

### 2. Public Methods

Must have a Javadoc comment. Focus on:

* High-level responsibility and integration flow.
* Non-obvious side effects or concurrency considerations.
* Preconditions or invariants not expressible in the type system.

---

## Checkstyle Configuration

Our Checkstyle configuration strictly enforces the presence of Javadoc headers on `public` classes and methods (
`MissingJavadocType`, `MissingJavadocMethodCheck`).