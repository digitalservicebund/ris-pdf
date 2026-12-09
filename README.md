# RIS PDF

Spring Boot service for generating PDFs for caselaw and literature publications.

The service checks the publication bucket and changelogs for documents that need PDFs, renders document-type-specific
HTML, calls the PDF service, and stores the generated PDFs in the publication bucket. Deployment is managed through
the `ris-pdf-infra` repository.

## Contributor Covenant Code of Conduct

Our code of conduct can be found in [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md). <br>

## Architecture Decision Records

The `doc/adr` directory contains [architecture decisions](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions).
For adding new records the [adr-tools](https://github.com/npryce/adr-tools) command-line tool is useful but not strictly necessary:

```bash
brew install adr-tools
```
