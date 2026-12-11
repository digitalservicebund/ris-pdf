# 8. Use uploaded PDF work as the changelog outbox

Date: 2026-12-11

## Status

Accepted

## Context

PDF upload and changelog publication are separate operations: a PDF may be uploaded successfully
while its output changelog cannot yet be written.

## Decision

1. Use persisted `PDF_UPLOADED` work records as the durable source for output PDF changelogs.
2. Mark included work `DONE` only after the changelog write succeeds.

## Consequences

The publisher can reconstruct its pending output from PostgreSQL after a restart, and a changelog
write failure leaves the uploaded records available for retry without rerendering their PDFs. No
separate outbox table or in-memory buffer is required.
