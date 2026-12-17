CREATE INDEX idx_pdf_work_processing_source
    ON pdf_document_work (bucket_name, prefix, source_xml_key)
    WHERE status = 'PROCESSING';
