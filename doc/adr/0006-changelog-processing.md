# 6. Process changelogs using snapshot-based checkpoints

Date: 2026-12-11

## Status

Accepted

## Context

The PDF service discovers published LegalDocML changes through the changelogs. S3 lists keys
lexicographically. A fixed snapshot lets the service leave changelogs arriving during a
scan for a later run; advancing a durable checkpoint only after work is accepted prevents failed
scans from skipping changes. Since enqueueing is idempotent, failed changelogs can be read again
from the beginning.

The service writes its own changelogs into the same prefix. Their paths do not identify
documentation-unit XML files, so they can be read normally without creating new work.

## Decision

Process a fixed snapshot of JSON changelogs in S3 key order, and advance the durable checkpoint only
after all applicable work is accepted. Process supported documentation-unit XML paths from
`changed` and `change_all`, ignore `deleted`.

## Consequences

The checkpoint follows S3 key order rather than event time, so the service relies on newly created
changelog keys sorting after the current checkpoint. Failed changelogs can be read again from the
beginning, so enqueueing must remain idempotent.
