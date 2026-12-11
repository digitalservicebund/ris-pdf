# RIS PDF

Spring Boot service for generating PDFs for caselaw and literature publications.

The service checks the publication bucket and changelogs for documents that need PDFs, renders document-type-specific
HTML, calls the PDF service, and stores the generated PDFs in the publication bucket. Deployment is managed through
the `ris-pdf-infra` repository.

## Local dependencies

Start PostgreSQL, MinIO, and WeasyPrint with Docker Compose:

```bash
mkdir -p local-data
docker compose up -d
```

The `minio-init` service creates buckets for all document types and mirrors matching folders under `./local-data`
to them. For example, put caselaw files in `./local-data/ris-pdf-local-caselaw/` and norms files in
`./local-data/ris-pdf-local-norms/`. Set `LOCAL_FILES_PATH` to use a different root directory. The mirror excludes
`.DS_Store` and does not delete objects already in MinIO. Re-run it after adding files with
`docker compose run --rm minio-init`. WeasyPrint is available at `http://localhost:8080`. The `local` Spring profile
configures the app to use these services; run it with:

```bash
./gradlew bootRun --args='--spring.profiles.active=local'
```

In IntelliJ, start the Compose dependencies from the Services tool window or terminal, then select the shared
`RIS PDF (local)` run configuration.

## Contributor Covenant Code of Conduct

Our code of conduct can be found in [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md). <br>

## Architecture Decision Records

The `doc/adr` directory contains [architecture decisions](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions).
For adding new records the [adr-tools](https://github.com/npryce/adr-tools) command-line tool is useful but not strictly necessary:

```bash
brew install adr-tools
```
