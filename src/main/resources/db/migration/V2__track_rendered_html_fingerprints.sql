ALTER TABLE pdf_document_work
    ADD COLUMN html_fingerprint TEXT;

ALTER TABLE pdf_document_work
    DROP CONSTRAINT pdf_document_work_status_check;

ALTER TABLE pdf_document_work
    ADD CONSTRAINT pdf_document_work_status_check
        CHECK (status IN (
            'PENDING',
            'PROCESSING',
            'PDF_UPLOADED',
            'DONE',
            'FAILED',
            'SOURCE_MISSING',
            'SKIPPED_UNCHANGED'
        ));

CREATE INDEX idx_pdf_work_html_fingerprint
    ON pdf_document_work (bucket_name, prefix, source_xml_key, updated_at DESC)
    WHERE html_fingerprint IS NOT NULL;
