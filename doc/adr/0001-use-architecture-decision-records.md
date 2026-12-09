# 1. Use Architecture Decision Records

Date: 2026-12-09

## Status

Accepted

## Context

The project needs lightweight, durable documentation for technical decisions that impact
architecture, operations, and delivery. Without a shared format, rationale gets lost in pull
requests and chat history, making future changes harder to reason about.

## Decision

Record architectural and cross-cutting technical decisions as ADRs in `doc/adr`.

Each ADR is stored as a numbered markdown file and should include context, the chosen option,
and key consequences.

## Consequences

Decision history becomes visible in one place and can be published to ris-reports.

Maintainers must keep ADRs current when important decisions are made or revisited.
