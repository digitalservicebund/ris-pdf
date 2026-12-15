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
