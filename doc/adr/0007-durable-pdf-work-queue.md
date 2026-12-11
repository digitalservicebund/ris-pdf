# 7. Use a durable queue for PDF work

Date: 2026-12-11

## Status

Accepted

## Context

PDF generation is asynchronous and can fail independently for each document. Work should survive
service restarts, duplicate changelog reads, and requests that arrive while a document is already
being processed. Multiple workers need to claim work without processing the same document
concurrently.

## Decision

Persist PDF work and its lifecycle in PostgreSQL.

## Consequences

We need a PostgreSQL database.
