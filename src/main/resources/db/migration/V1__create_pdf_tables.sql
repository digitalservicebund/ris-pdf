CREATE TABLE pdf_bucket_state
(
    bucket_name                   TEXT        NOT NULL,
    prefix                        TEXT        NOT NULL,
    last_processed_changelog_key  TEXT,
    updated_at                    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (bucket_name, prefix)
);

CREATE TABLE pdf_document_work
(
    id                  UUID PRIMARY KEY,
    bucket_name         TEXT        NOT NULL,
    prefix              TEXT        NOT NULL,
    source_xml_key      TEXT        NOT NULL,
    status              TEXT        NOT NULL
        CHECK (status IN ('PENDING', 'PROCESSING', 'PDF_UPLOADED', 'DONE', 'FAILED', 'SOURCE_MISSING')),
    last_input_event_key TEXT,
    attempt_count       INT         NOT NULL DEFAULT 0,
    next_attempt_at     TIMESTAMPTZ,
    lease_until         TIMESTAMPTZ,
    last_error          TEXT,
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    pdf_uploaded_at     TIMESTAMPTZ,
    completed_at        TIMESTAMPTZ
);

-- at most one pending job per source file; further events are coalesced into it
CREATE UNIQUE INDEX uq_pdf_work_pending
    ON pdf_document_work (bucket_name, prefix, source_xml_key)
    WHERE status = 'PENDING';

CREATE INDEX idx_pdf_work_due
    ON pdf_document_work (next_attempt_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_pdf_work_expired_lease
    ON pdf_document_work (lease_until)
    WHERE status = 'PROCESSING';

CREATE INDEX idx_pdf_work_uploaded
    ON pdf_document_work (bucket_name, prefix)
    WHERE status = 'PDF_UPLOADED';
