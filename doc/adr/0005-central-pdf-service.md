# 5. Centralize PDF generation in `ris-pdf`

Date: 2026-12-11

## Status

Accepted

## Context

PDF and HTML generation currently happen as steps in stream-specific publication workflows and are
closely coupled to LegalDocML generation. For caselaw, these steps cannot currently be run
independently of the migration job. At the same time, PDF generation is needed across multiple
streams, and implementing similar logic in each of their repositories would duplicate code and
require maintainers to understand and operate several codebases.

The stream-specific transformation logic is already available through the shared
`ris-html-transformation` library, and streams publish LegalDocML changes through bucket changelogs.
PDF generation already has a delay after LegalDocML publication in the existing workflow.

## Decision

Treat PDF generation separate from the stream migration applications. A central `ris-pdf` service 
consumes bucket changelogs, uses published LegalDocML as input, creates HTML through 
`ris-html-transformation`, and generates and publishes the corresponding PDFs.

The stream applications remain responsible for deleting PDFs when they withdraw the corresponding
LegalDocML document.

## Consequences

PDF generation, queuing, and rate limiting can be implemented and operated once, rather than
duplicated across stream repositories. The central service can be scaled independently, and PDF
failures or delays do not need to hold up LegalDocML migration and publication.

PDF availability may lag behind LegalDocML publication. Streams must account for the associated PDF
when withdrawing a document, while the central service needs access to the relevant publication
buckets.
