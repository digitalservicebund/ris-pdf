# 3. PDF-Variant & Version

Date: 2025-10-01

Updated: 2026-09-23 - Weasyprint, after a request by us, now supports PDF/A-2a natively

## Status

Accepted

## Context

There are different kinds of PDF files. We need to decide which one we want to comply with.

There are different **PDF/A** conformance levels and versions.
The Bundesarchive recommends using PDF/A-2a, PDF/A-2u, PDF/A-2b, PDF/A-1a, ... in that order.[^1]

The newest PDF-Version supported by _PDF/A-2u_ and _PDF/A-2a_ is _PDF 1.7_. _PDF 2.0_ is not compatible with
_PDF/A-2u_ or _PDF/A-2a_.

_PDF/A-2a_ enforces that the PDF is accessible. For accessibility there are also the PDF variants _PDF/UA-1_ and
_PDF/UA-2_. _PDF/UA-2_ requires _PDF 2.0_.

## Decision

We create **PDF/A-2a** files in **PDF-Version 1.7**.

We do not indicate _PDF/UA-1_ compliance, even though the created files should comply to it (with the exception to the rule
checking that the metadata indicate _PDF/UA-1_ compliance).

## Consequences

We create PDF-files in a version that is both accessible and also long-term-archivable.

[^1]: https://www.bundesarchiv.de/assets/bundesarchiv/de/Downloads/Erklaerungen/beratungsangebote-grundl-sgv-empfehlungen-pdf-a-versionen.pdf
