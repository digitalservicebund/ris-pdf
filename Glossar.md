# Glossar

| Term                   | Definition                                                               |
|------------------------|--------------------------------------------------------------------------|
| **Bucket**             | An S3 storage container for published documents and generated PDFs.      |
| **Changelog**          | A JSON record of changes to the data in a bucket.                        |
| **`change_all`**       | A changelog flag indicating that all documents in a bucket have changed. |
| **Checkpoint**         | The key of the last fully processed input changelog.                     |
| **Documentation unit** | An individual published item for which the service generates a PDF.      |
| **Lease**              | A time-limited claim on a work item.                                     |
| **PDF key**            | The S3 key identifying a generated PDF.                                  |
| **PDF/A-2a**           | A conformance level for PDF documents.                                   |
| **Retry**              | Another processing attempt after a failure.                              |
| **WeasyPrint**         | A service that converts HTML into PDF documents.                         |
| **Work item**          | A persisted request to generate a PDF for a source document.             |
